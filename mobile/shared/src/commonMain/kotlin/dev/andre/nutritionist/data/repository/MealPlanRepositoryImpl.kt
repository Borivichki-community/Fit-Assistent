package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.data.local.dao.LocalMealPlanDao
import dev.andre.nutritionist.data.mapper.MealPlanEntityMapper.toDomain
import dev.andre.nutritionist.data.mapper.MealPlanEntityMapper.toEntity
import dev.andre.nutritionist.data.mapper.MealPlanEntityMapper.toItemEntities
import dev.andre.nutritionist.data.remote.RecipeRemoteDataSource
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.MealPlanSearchCriteria
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.PagedResult
import dev.andre.nutritionist.domain.model.SyncStatus
import dev.andre.nutritionist.domain.repository.MealPlanRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.sync.SyncScheduler

class MealPlanRepositoryImpl(
    private val localMealPlanDao: LocalMealPlanDao,
    private val remoteDataSource: RecipeRemoteDataSource,
    private val dispatchers: CoroutineDispatchers,
    private val syncScheduler: SyncScheduler? = null,
) : MealPlanRepository {

    override suspend fun searchMealPlans(
        criteria: MealPlanSearchCriteria,
    ): Result<PagedResult<MealPlanTemplate>> =
        withContext(dispatchers.io) {
            remoteDataSource.searchMealPlans(criteria)
                .map { page -> page.copy(items = page.items.map { keepPendingOrCache(it) }) }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                }
        }

    override fun observeCachedMealPlans(): Flow<List<MealPlanTemplate>> =
        localMealPlanDao.observeAllPlans().map { plans -> plans.map { it.toDomain() } }

    override suspend fun getCachedMealPlans(query: String): Result<List<MealPlanTemplate>> =
        withContext(dispatchers.io) {
            runCatching {
                observeCachedMealPlans().first()
                    .filter { query.isBlank() || it.title.contains(query.trim(), ignoreCase = true) }
            }.onFailure { if (it is CancellationException) throw it }
        }

    override suspend fun getMealPlanById(id: MealPlanTemplateId): Result<MealPlanTemplate> =
        withContext(dispatchers.io) {
            // Неотправленное изменение новее того, что лежит на сервере.
            localMealPlanDao.getPlanWithItems(id.raw)
                ?.takeIf { it.plan.syncStatus == SyncStatus.PENDING.name }
                ?.let { return@withContext Result.success(it.toDomain()) }
            remoteDataSource.getMealPlan(id)
                .onSuccess { plan ->
                    cachePlan(plan)
                }
                .recoverCatching { error ->
                    if (error is CancellationException) throw error
                    val cached = localMealPlanDao.getPlanWithItems(id.raw)
                    if (cached != null) {
                        cached.toDomain()
                    } else {
                        throw error
                    }
                }
        }

    override suspend fun saveMealPlan(plan: MealPlanTemplate): Result<MealPlanTemplate> =
        withContext(dispatchers.io) {
            val idempotencyKey = IdempotencyKey.generate().raw
            val remoteResult = if (plan.version == 0L) {
                remoteDataSource.createMealPlan(plan, idempotencyKey = idempotencyKey)
            } else {
                remoteDataSource.updateMealPlan(plan, idempotencyKey = idempotencyKey)
            }

            remoteResult
                .onSuccess { savedPlan ->
                    if (savedPlan.id != plan.id) {
                        localMealPlanDao.deleteById(plan.id.raw)
                    }
                    cachePlan(savedPlan)
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                }
        }

    override suspend fun updateMealPlan(plan: MealPlanTemplate): Result<MealPlanTemplate> =
        withContext(dispatchers.io) {
            val key = IdempotencyKey.generate().raw
            remoteDataSource.updateMealPlan(plan, idempotencyKey = key)
                .onSuccess { cachePlan(it) }
                .recoverCatching { error ->
                    if (error is CancellationException) throw error
                    if (error !is DomainError.NetworkUnavailable) throw error
                    keepForLater(plan, key)
                }
        }

    override suspend fun syncPendingMealPlans(userId: UserId): Result<Unit> =
        withContext(dispatchers.io) {
            for (cached in localMealPlanDao.getPendingPlans(userId.raw)) {
                val key = cached.plan.pendingKey ?: IdempotencyKey.generate().raw
                val sent = remoteDataSource.updateMealPlan(cached.toDomain(), idempotencyKey = key)
                val error = sent.exceptionOrNull()
                if (error is CancellationException) throw error
                if (error is DomainError.NetworkUnavailable) return@withContext Result.failure(error)
                // Пока шла отправка, план могли изменить ещё раз: новое изменение остаётся в очереди.
                val current = localMealPlanDao.getPlanWithItems(cached.plan.id)
                if (current?.plan?.pendingKey != cached.plan.pendingKey) continue
                val saved = sent.getOrNull()
                if (saved != null) {
                    cachePlan(saved)
                } else {
                    // Сервер отверг изменение: повторять нечего, дальше действует его версия.
                    localMealPlanDao.updateSyncStatus(cached.plan.id, SyncStatus.FAILED.name)
                }
            }
            Result.success(Unit)
        }

    override suspend fun deleteMealPlan(id: MealPlanTemplateId): Result<Unit> =
        withContext(dispatchers.io) {
            val idempotencyKey = IdempotencyKey.generate().raw
            remoteDataSource.deleteMealPlan(id, idempotencyKey = idempotencyKey)
                .onSuccess {
                    localMealPlanDao.deleteById(id.raw)
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                }
        }

    private suspend fun keepPendingOrCache(remote: MealPlanTemplate): MealPlanTemplate {
        val local = localMealPlanDao.getPlanWithItems(remote.id.raw)
        if (local?.plan?.syncStatus == SyncStatus.PENDING.name) return local.toDomain()
        cachePlan(remote)
        return remote
    }

    private suspend fun keepForLater(plan: MealPlanTemplate, key: String): MealPlanTemplate {
        localMealPlanDao.upsertPlanWithItems(
            plan = plan.toEntity(syncStatus = SyncStatus.PENDING).copy(pendingKey = key),
            items = plan.toItemEntities(),
        )
        syncScheduler?.scheduleDiarySync()
        return plan.copy(isPendingSync = true)
    }

    private suspend fun cachePlan(plan: MealPlanTemplate) {
        localMealPlanDao.upsertPlanWithItems(
            plan = plan.toEntity(syncStatus = SyncStatus.SYNCED),
            items = plan.toItemEntities(),
        )
    }
}
