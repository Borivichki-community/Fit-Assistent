package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.data.local.dao.CatalogSearchHistoryDao
import dev.andre.nutritionist.data.local.entity.CatalogSearchEntryEntity
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.CatalogSearchHistoryRepository
import dev.andre.nutritionist.domain.repository.CatalogSearchQuery
import kotlin.time.Clock

class CatalogSearchHistoryRepositoryImpl(
    private val dao: CatalogSearchHistoryDao,
    private val nowEpochMs: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) : CatalogSearchHistoryRepository {
    override suspend fun record(userId: UserId, query: String) {
        val clean = query.trim().replace(SPACES, " ")
        if (clean.isEmpty()) return
        dao.saveRecent(
            CatalogSearchEntryEntity(
                userId = userId.raw,
                normalizedQuery = clean.lowercase(),
                query = clean,
                searchedAt = nowEpochMs(),
            ),
            limit = HISTORY_LIMIT,
        )
    }

    override suspend fun recent(userId: UserId): List<CatalogSearchQuery> =
        dao.recent(userId.raw).map { CatalogSearchQuery(it.query, it.searchedAt) }

    private companion object {
        val SPACES = Regex("\\s+")
        const val HISTORY_LIMIT = 50
    }
}
