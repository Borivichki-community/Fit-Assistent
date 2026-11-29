package dev.andre.nutritionist.android.settings

import android.content.Context
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.repository.PlatformCache
import kotlinx.coroutines.withContext

/** Очищает каталог кэша приложения; сам каталог остаётся. */
class AndroidFileCache(
    private val context: Context,
    private val dispatchers: CoroutineDispatchers,
) : PlatformCache {
    override suspend fun clear() {
        withContext(dispatchers.io) {
            context.cacheDir.listFiles().orEmpty().forEach { it.deleteRecursively() }
        }
    }
}
