package dev.andre.nutritionist.domain.repository

import dev.andre.nutritionist.domain.model.UserId

/** Платформенный кэш файлов (картинки, временные файлы). */
fun interface PlatformCache {
    suspend fun clear()
}

interface LocalCacheRepository {
    /**
     * Удаляет только то, что можно загрузить повторно: историю поиска, копии чужих рецептов и планов
     * и файлы кэша. Дневник, неотправленные изменения, избранное и профиль сохраняются.
     */
    suspend fun clear(userId: UserId): Result<Unit>
}
