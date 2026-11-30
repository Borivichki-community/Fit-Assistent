package dev.andre.nutritionist.fake

import dev.andre.nutritionist.data.local.dao.MealRecordDao
import dev.andre.nutritionist.data.local.entity.MealRecordEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeMealRecordDao : MealRecordDao {

    // mutable by design: test control
    val records = mutableMapOf<String, MealRecordEntity>()
    private val recordsFlow = MutableStateFlow<List<MealRecordEntity>>(emptyList())
    var shouldThrow: Throwable? = null

    override suspend fun insert(record: MealRecordEntity) {
        val error = shouldThrow
        if (error != null) throw error
        records[record.id] = record
        recordsFlow.value = records.values.toList()
    }

    override suspend fun countAllIncludingDeleted(): Int {
        val error = shouldThrow
        if (error != null) throw error
        return records.size
    }

    override suspend fun getById(userId: String, id: String): MealRecordEntity? {
        failIfAsked()
        return records[id]?.takeIf { it.userId == userId }
    }

    override suspend fun getPendingRecords(userId: String): List<MealRecordEntity> {
        failIfAsked()
        return own(userId).filter { !it.isDeleted && it.syncStatus == "PENDING" }
    }

    override suspend fun getPendingDeletedRecords(userId: String): List<MealRecordEntity> {
        failIfAsked()
        return own(userId).filter { it.isDeleted && it.syncStatus == "DELETED_PENDING" }
    }

    override suspend fun getFailedRecords(userId: String): List<MealRecordEntity> {
        failIfAsked()
        return own(userId).filter { it.syncStatus == "FAILED" }
    }

    override suspend fun requeueFailed(userId: String) {
        requeue(userId, deleted = false, status = "PENDING")
    }

    override suspend fun requeueFailedDeletes(userId: String) {
        requeue(userId, deleted = true, status = "DELETED_PENDING")
    }

    private fun requeue(userId: String, deleted: Boolean, status: String) {
        own(userId).filter { it.syncStatus == "FAILED" && it.isDeleted == deleted }.forEach {
            records[it.id] = it.copy(syncStatus = status)
        }
        publish()
    }

    override suspend fun updateSyncStatus(userId: String, id: String, status: String) {
        failIfAsked()
        change(userId, id) { it.copy(syncStatus = status) }
    }

    override suspend fun markAsDeleted(userId: String, id: String, status: String) {
        failIfAsked()
        change(userId, id) { it.copy(isDeleted = true, syncStatus = status) }
    }

    override suspend fun markSynced(userId: String, id: String) {
        failIfAsked()
        change(userId, id) { if (it.isDeleted) it else it.copy(syncStatus = "SYNCED") }
    }

    override suspend fun getDeletedIds(userId: String): List<String> {
        failIfAsked()
        return own(userId).filter { it.isDeleted }.map { it.id }
    }

    override fun getDailyRecordsFlow(userId: String, fromEpoch: Long, toEpoch: Long): Flow<List<MealRecordEntity>> {
        return recordsFlow.map { list ->
            list.filter { it.userId == userId && !it.isDeleted && it.recordedAtEpoch in fromEpoch..toEpoch }
                .sortedBy { it.recordedAtEpoch }
        }
    }

    override suspend fun getDailyRecords(userId: String, fromEpoch: Long, toEpoch: Long): List<MealRecordEntity> {
        failIfAsked()
        return own(userId)
            .filter { !it.isDeleted && it.recordedAtEpoch in fromEpoch..toEpoch }
            .sortedBy { it.recordedAtEpoch }
    }

    override suspend fun deletePermanently(userId: String, id: String) {
        failIfAsked()
        if (records[id]?.userId == userId) records.remove(id)
        publish()
    }

    override suspend fun getUnownedRecords(): List<MealRecordEntity> {
        failIfAsked()
        return own("")
    }

    override suspend fun claimUnowned(userId: String, ids: List<String>) {
        failIfAsked()
        ids.forEach { id -> change("", id) { it.copy(userId = userId) } }
    }

    private fun own(userId: String) = records.values.filter { it.userId == userId }

    private fun change(userId: String, id: String, transform: (MealRecordEntity) -> MealRecordEntity) {
        val existing = records[id]?.takeIf { it.userId == userId } ?: return
        records[id] = transform(existing)
        publish()
    }

    private fun publish() {
        recordsFlow.value = records.values.toList()
    }

    private fun failIfAsked() {
        shouldThrow?.let { throw it }
    }

    fun reset() {
        records.clear()
        recordsFlow.value = emptyList()
        shouldThrow = null
    }
}
