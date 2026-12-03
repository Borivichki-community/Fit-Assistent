package dev.andre.nutritionist.android.media

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.PhotoRef
import dev.andre.nutritionist.domain.repository.PhotoRepository
import kotlinx.coroutines.withContext

/** Источник изображений для интерфейса. */
interface PhotoLoader {
    /** Уже раскодированное фото из памяти, чтобы список не мигал при прокрутке. */
    fun cached(ref: PhotoRef): ImageBitmap?

    suspend fun load(ref: PhotoRef): ImageBitmap?
}

/** Без загрузчика (в превью и тестах экранов) вместо фото показываются заглушки. */
val LocalPhotoLoader = staticCompositionLocalOf<PhotoLoader> {
    object : PhotoLoader {
        override fun cached(ref: PhotoRef): ImageBitmap? = null

        override suspend fun load(ref: PhotoRef): ImageBitmap? = null
    }
}

/** Держит в памяти последние фото; на диске их хранит репозиторий. */
class RepositoryPhotoLoader(
    private val repository: PhotoRepository,
    private val dispatchers: CoroutineDispatchers,
) : PhotoLoader {

    private val memory = object : LruCache<PhotoRef, ImageBitmap>(MEMORY_LIMIT_KB) {
        override fun sizeOf(key: PhotoRef, value: ImageBitmap): Int =
            value.width * value.height * BYTES_PER_PIXEL / 1024
    }

    override fun cached(ref: PhotoRef): ImageBitmap? = memory.get(ref)

    override suspend fun load(ref: PhotoRef): ImageBitmap? {
        memory.get(ref)?.let { return it }
        val content = repository.load(ref).getOrNull() ?: return null
        val image = withContext(dispatchers.default) {
            BitmapFactory.decodeByteArray(content, 0, content.size)?.asImageBitmap()
        }
        if (image != null) memory.put(ref, image)
        return image
    }

    private companion object {
        const val MEMORY_LIMIT_KB = 32 * 1024
        const val BYTES_PER_PIXEL = 4
    }
}
