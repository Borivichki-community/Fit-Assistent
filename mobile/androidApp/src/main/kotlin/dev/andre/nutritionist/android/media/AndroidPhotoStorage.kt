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
import dev.andre.nutritionist.domain.model.ProgressAlbum
import dev.andre.nutritionist.domain.model.ProgressPhoto
import dev.andre.nutritionist.domain.model.ProgressPose
import dev.andre.nutritionist.domain.repository.ProgressPhotoQueue
import kotlinx.datetime.LocalDate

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
        is PhotoTarget.OfExercise -> File(directory(), "exercise-${target.id.raw.encodeId()}.jpg")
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

/**
 * Фото прогресса без связи: на каждое файл `<номер>.jpg` и строка `<день>|<ракурс>` рядом, всё в папке владельца.
 * Последний список с сервера лежит в `album.txt`: первая строка - открыт ли доступ тренеру, дальше `номер|день|ракурс`.
 */
class AndroidProgressPhotoQueue(
    private val context: Context,
    private val dispatchers: CoroutineDispatchers,
) : ProgressPhotoQueue {

    override suspend fun queued(owner: UserId): List<ProgressPhoto> = withContext(dispatchers.io) {
        folder(owner).listFiles().orEmpty().filter { it.extension == "meta" }.mapNotNull { meta ->
            val (day, pose) = meta.readText().split('|').takeIf { it.size == 2 } ?: return@mapNotNull null
            photoOf(meta.nameWithoutExtension, day, pose.toIntOrNull())
        }.sortedByDescending { it.day }
    }

    override suspend fun put(owner: UserId, photo: ProgressPhoto, content: ByteArray) {
        withContext(dispatchers.io) {
            val dir = folder(owner).apply { mkdirs() }
            File(dir, "${photo.id.raw}.jpg").writeBytes(content)
            // Описание пишется последним: фото без него не считается добавленным.
            File(dir, "${photo.id.raw}.meta").writeText("${photo.day}|${photo.pose.ordinal + 1}")
        }
    }

    override suspend fun read(owner: UserId, id: ImageId): ByteArray? = withContext(dispatchers.io) {
        safe(id)?.let { File(folder(owner), "$it.jpg") }?.takeIf { it.isFile }?.readBytes()
    }

    override suspend fun remove(owner: UserId, id: ImageId) {
        withContext(dispatchers.io) {
            val name = safe(id) ?: return@withContext
            File(folder(owner), "$name.meta").delete()
            File(folder(owner), "$name.jpg").delete()
        }
    }

    override suspend fun lastAlbum(owner: UserId): ProgressAlbum? = withContext(dispatchers.io) {
        val lines = File(folder(owner), ALBUM_FILE).takeIf { it.isFile }?.readLines() ?: return@withContext null
        val photos = lines.drop(1).mapNotNull { line ->
            val parts = line.split('|')
            if (parts.size == 3) photoOf(parts[0], parts[1], parts[2].toIntOrNull()) else null
        }
        ProgressAlbum(photos, sharedWithCoach = lines.firstOrNull() == "1")
    }

    override suspend fun saveAlbum(owner: UserId, album: ProgressAlbum) {
        withContext(dispatchers.io) {
            val dir = folder(owner).apply { mkdirs() }
            val lines = listOf(if (album.sharedWithCoach) "1" else "0") +
                album.photos.map { "${it.id.raw}|${it.day}|${it.pose.ordinal + 1}" }
            File(dir, ALBUM_FILE).writeText(lines.joinToString("\n"))
        }
    }

    private fun photoOf(id: String, day: String, pose: Int?): ProgressPhoto? {
        val known = pose?.let { ProgressPose.entries.getOrNull(it - 1) } ?: return null
        val date = runCatching { LocalDate.parse(day) }.getOrNull() ?: return null
        return safe(ImageId(id))?.let { ProgressPhoto(ImageId(it), date, known) }
    }

    private fun safe(id: ImageId): String? =
        id.raw.takeIf { raw -> raw.isNotEmpty() && raw.all { it.isLetterOrDigit() || it == '-' } }

    private fun folder(owner: UserId): File {
        val name = owner.raw.encodeToByteArray().joinToString("") { "%02x".format(it) }
        return File(File(context.filesDir, "progress-photos"), name)
    }

    private companion object {
        const val ALBUM_FILE = "album.txt"
    }
}
