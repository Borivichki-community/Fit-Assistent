package dev.andre.nutritionist.domain.repository

import dev.andre.nutritionist.domain.model.UserId

data class CatalogSearchQuery(val text: String, val searchedAtEpochMs: Long)

interface CatalogSearchHistoryRepository {
    suspend fun record(userId: UserId, query: String)
    suspend fun recent(userId: UserId): List<CatalogSearchQuery>
}
