package dev.andre.nutritionist.fake

import dev.andre.nutritionist.data.local.dao.DeviceProductDao
import dev.andre.nutritionist.data.local.entity.DeviceProductEntity
import dev.andre.nutritionist.domain.model.SyncStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeDeviceProductDao : DeviceProductDao {

    // mutable by design: test storage
    val rows = MutableStateFlow<Map<String, DeviceProductEntity>>(emptyMap())

    override fun observeAll(): Flow<List<DeviceProductEntity>> =
        rows.map { all -> all.values.sortedByDescending { it.card.savedAt } }

    override suspend fun upsert(entity: DeviceProductEntity) {
        rows.value = rows.value + (entity.card.id to entity)
    }

    override suspend fun getById(id: String): DeviceProductEntity? = rows.value[id]

    override suspend fun deleteById(id: String) {
        rows.value = rows.value - id
    }

    override suspend fun getPending(authorId: String): List<DeviceProductEntity> =
        rows.value.values
            .filter { it.syncStatus == SyncStatus.PENDING.name && it.card.authorId == authorId }
            .sortedBy { it.card.savedAt }

    override suspend fun findCopy(originId: String, authorId: String): DeviceProductEntity? =
        rows.value.values
            .filter { it.card.originId == originId && it.card.authorId == authorId }
            .maxByOrNull { it.card.savedAt }

    override fun observeCopiedOrigins(authorId: String): Flow<List<String>> =
        rows.map { all -> all.values.filter { it.card.authorId == authorId }.mapNotNull { it.card.originId } }

    override suspend fun deleteSyncedOfOthers(userId: String) {
        rows.value = rows.value.filterValues {
            it.syncStatus != SyncStatus.SYNCED.name || it.card.authorId == userId
        }
    }
}
