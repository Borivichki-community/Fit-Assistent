package dev.andre.nutritionist.android.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import androidx.core.net.toUri
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.ImageId
import dev.andre.nutritionist.domain.repository.PhotoCache
import dev.andre.nutritionist.domain.repository.PhotoProcessor
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.AvatarStore
import dev.andre.nutritionist.domain.repository.StoredAvatar
import dev.andre.nutritionist.domain.model.PhotoTarget
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.repository.PendingPhotoStore

private const val MAX_SIDE = 1600
private const val MAX_BYTES = 2 * 1024 * 1024
private const val START_QUALITY = 85
private const val QUALITY_STEP = 15
private const val MIN_QUALITY = 40

/** Файлы фотографий лежат в кэше приложения, поэтому их удаляет «Очистить локальный кэш». */
class AndroidPhotoCache(
    private val context: Context,
    private val dispatchers: CoroutineDispatchers,
) : PhotoCache {

    override suspend fun read(id: ImageId): ByteArray? = withContext(dispatchers.io) {
        file(id)?.takeIf { it.isFile }?.readBytes()
    }

    override suspend fun write(id: ImageId, content: ByteArray) {
        withContext(dispatchers.io) {
            val target = file(id) ?: return@withContext
            try {
                target.parentFile?.mkdirs()
                // Запись через временный файл не оставляет в кэше обрезанных фото.
                val temporary = File(target.parentFile, target.name + ".part")
                temporary.writeBytes(content)
                if (!temporary.renameTo(target)) temporary.delete()
            } catch (_: IOException) {
                // Без кэша фото будет загружено повторно.
            }
        }
    }

    /** Идентификатор приходит с сервера, поэтому имя файла проверяется. */
    private fun file(id: ImageId): File? =
        id.raw.takeIf { raw -> raw.isNotEmpty() && raw.all { it.isLetterOrDigit() || it == '-' } }
            ?.let { File(File(context.cacheDir, "photos"), "$it.jpg") }
}

/** Лежит в файлах приложения, а не в кэше: неотправленное фото нельзя потерять при очистке. */
class AndroidAvatarStore(
    private val context: Context,
    private val dispatchers: CoroutineDispatchers,
) : AvatarStore {

    override suspend fun read(userId: UserId): StoredAvatar? = withContext(dispatchers.io) {
        val id = file(userId, "id").takeIf { it.isFile }?.readText()
        val pending = file(userId, "jpg").takeIf { it.isFile }?.readBytes()
        if (id == null && pending == null) {
            null
        } else {
            StoredAvatar(id?.takeIf { it.isNotBlank() }?.let(::ImageId), pending)
        }
    }

    override suspend fun write(userId: UserId, avatar: StoredAvatar) {
        withContext(dispatchers.io) {
            val queued = file(userId, "jpg")
            queued.parentFile?.mkdirs()
            val pending = avatar.pending
            if (pending == null) queued.delete() else queued.writeBytes(pending)
            file(userId, "id").writeText(avatar.imageId?.raw.orEmpty())
        }
    }

    /** Имя файла строится из байтов идентификатора, поэтому в нём не бывает разделителей пути. */
    private fun file(userId: UserId, extension: String): File {
        val name = userId.raw.encodeToByteArray().joinToString("") { "%02x".format(it) }
        return File(File(context.filesDir, "avatars"), "$name.$extension")
    }
}

/** Фото своих карточек, выбранные без связи: по файлу на карточку, пустой файл означает удаление. */
class AndroidPendingPhotoStore(
    private val context: Context,
    private val dispatchers: CoroutineDispatchers,
) : PendingPhotoStore {

    override suspend fun read(target: PhotoTarget): ByteArray? = withContext(dispatchers.io) {
        file(target)?.takeIf { it.isFile }?.readBytes()
    }

    override suspend fun write(target: PhotoTarget, content: ByteArray?) {
        withContext(dispatchers.io) {
            val queued = file(target) ?: return@withContext
            if (content == null) {
                queued.delete()
            } else {
                queued.parentFile?.mkdirs()
                queued.writeBytes(content)
            }
        }
    }

    override suspend fun targets(): List<PhotoTarget> = withContext(dispatchers.io) {
        directory().listFiles().orEmpty().mapNotNull { file ->
            val id = file.name.substringAfter('-').removeSuffix(".jpg").decodeId() ?: return@mapNotNull null
            when (file.name.substringBefore('-')) {
                PRODUCT -> PhotoTarget.OfProduct(ProductId(id))
                RECIPE -> PhotoTarget.OfRecipe(RecipeId(id))
                else -> null
            }
        }
    }

    private fun directory() = File(context.filesDir, "pending_photos")

    /** Фото профиля хранит [AndroidAvatarStore]. */
    private fun file(target: PhotoTarget): File? = when (target) {
        is PhotoTarget.OfProduct -> File(directory(), "$PRODUCT-${target.id.raw.encodeId()}.jpg")
        is PhotoTarget.OfRecipe -> File(directory(), "$RECIPE-${target.id.raw.encodeId()}.jpg")
        is PhotoTarget.OfUser -> null
    }

    /** Имя файла строится из байтов идентификатора, поэтому в нём не бывает разделителей пути. */
    private fun String.encodeId(): String = encodeToByteArray().joinToString("") { "%02x".format(it) }

    private fun String.decodeId(): String? = runCatching {
        chunked(2).map { it.toInt(16).toByte() }.toByteArray().decodeToString()
    }.getOrNull()?.takeIf { it.isNotEmpty() }

    private companion object {
        const val PRODUCT = "product"
        const val RECIPE = "recipe"
    }
}

/** Читает выбранное изображение с учётом поворота снимка и уменьшает его перед отправкой. */
class AndroidPhotoProcessor(
    private val context: Context,
    private val dispatchers: CoroutineDispatchers,
) : PhotoProcessor {

    override suspend fun prepareJpeg(sourceUri: String): Result<ByteArray> = withContext(dispatchers.default) {
        try {
            val source = ImageDecoder.createSource(context.contentResolver, sourceUri.toUri())
            val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val longest = max(info.size.width, info.size.height)
                if (longest > MAX_SIDE) {
                    val scale = MAX_SIDE.toFloat() / longest
                    decoder.setTargetSize(
                        max(1, (info.size.width * scale).roundToInt()),
                        max(1, (info.size.height * scale).roundToInt()),
                    )
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
            Result.success(compress(bitmap))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun compress(bitmap: Bitmap): ByteArray {
        var quality = START_QUALITY // mutable by design: подбор качества под ограничение размера
        while (true) {
            val output = ByteArrayOutputStream()
            check(bitmap.compress(Bitmap.CompressFormat.JPEG, quality, output)) { "JPEG encoding failed" }
            if (output.size() <= MAX_BYTES) return output.toByteArray()
            check(quality > MIN_QUALITY) { "Image is too large even after compression" }
            quality -= QUALITY_STEP
        }
    }
}
