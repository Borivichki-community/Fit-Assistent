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
import dev.andre.nutritionist.data.local.entity.LocalMealPlanWithItems
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.settings.AppSettingsRepository

/** Идентификатор плана, которого ещё нет на сервере. */
private const val LOCAL_PREFIX = "local-"

private val MealPlanTemplateId.isLocalOnly: Boolean get() = raw.startsWith(LOCAL_PREFIX)

class MealPlanRepositoryImpl(
    private val localMealPlanDao: LocalMealPlanDao,
    private val remoteDataSource: RecipeRemoteDataSource,
    private val dispatchers: CoroutineDispatchers,
    private val syncScheduler: SyncScheduler? = null,
    private val settings: AppSettingsRepository? = null,
) : MealPlanRepository {

    override suspend fun searchMealPlans(
        criteria: MealPlanSearchCriteria,
    ): Result<PagedResult<MealPlanTemplate>> =
        withContext(dispatchers.io) {
            remoteDataSource.searchMealPlans(criteria)
                .map { page ->
                    val remote = page.items.mapNotNull { keepPendingOrCache(it) }
                    page.copy(items = createdOffline(criteria) + remote)
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                }
        }

    override fun observeCachedMealPlans(): Flow<List<MealPlanTemplate>> =
        localMealPlanDao.observeAllPlans().map { plans ->
            plans.filter { it.plan.syncStatus != SyncStatus.DELETED_PENDING.name }.map { it.toDomain() }
        }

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
            val local = localMealPlanDao.getPlanWithItems(id.raw)
            if (local?.plan?.syncStatus == SyncStatus.DELETED_PENDING.name) {
                return@withContext Result.failure(DomainError.NotFound(entity = "MealPlan", id = id.raw))
            }
            if (local != null && (id.isLocalOnly || local.plan.syncStatus == SyncStatus.PENDING.name)) {
                return@withContext Result.success(local.toDomain())
            }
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
            // План, которого нет на сервере, правится только на устройстве до первой отправки.
            if (plan.id.isLocalOnly) return@withContext runCatching { keepForLater(plan, pendingKeyOf(plan.id)) }
            val idempotencyKey = IdempotencyKey.generate().raw
            val isNew = plan.version == 0L
            val remoteResult = if (isNew) {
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
                .recoverCatching { error ->
                    if (error is CancellationException) throw error
                    if (error !is DomainError.NetworkUnavailable) throw error
                    val queued = if (isNew) {
                        plan.withId(MealPlanTemplateId(LOCAL_PREFIX + IdempotencyKey.generate().raw))
                    } else {
                        plan
                    }
                    keepForLater(queued, idempotencyKey)
                }
        }

    override suspend fun updateMealPlan(plan: MealPlanTemplate): Result<MealPlanTemplate> =
        withContext(dispatchers.io) {
            if (plan.id.isLocalOnly) return@withContext runCatching { keepForLater(plan, pendingKeyOf(plan.id)) }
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
                val failure = if (MealPlanTemplateId(cached.plan.id).isLocalOnly) {
                    sendCreation(cached)
                } else {
                    sendUpdate(cached)
                }
                if (failure != null) return@withContext Result.failure(failure)
            }
            for (id in localMealPlanDao.getPendingDeletedIds(userId.raw)) {
                val key = IdempotencyKey.generate().raw
                val error = remoteDataSource.deleteMealPlan(MealPlanTemplateId(id), idempotencyKey = key)
                    .exceptionOrNull()
                if (error is CancellationException) throw error
                when (error) {
                    is DomainError.NetworkUnavailable -> return@withContext Result.failure(error)
                    null, is DomainError.NotFound -> localMealPlanDao.deleteById(id)
                    // Сервер не дал удалить: план снова виден, и пользователь может разобраться.
                    else -> localMealPlanDao.updateSyncStatus(id, SyncStatus.FAILED.name)
                }
            }
            Result.success(Unit)
        }

    override suspend fun deleteMealPlan(id: MealPlanTemplateId): Result<Unit> =
        withContext(dispatchers.io) {
            if (id.isLocalOnly) {
                return@withContext runCatching {
                    localMealPlanDao.deleteById(id.raw)
                    replaceShown(id, null)
                }
            }
            val idempotencyKey = IdempotencyKey.generate().raw
            remoteDataSource.deleteMealPlan(id, idempotencyKey = idempotencyKey)
                .onSuccess {
                    localMealPlanDao.deleteById(id.raw)
                    replaceShown(id, null)
                }
                .recoverCatching { error ->
                    if (error is CancellationException) throw error
                    // Без сохранённой копии откладывать нечего: запись об удалении негде держать.
                    if (error !is DomainError.NetworkUnavailable ||
                        localMealPlanDao.getPlanWithItems(id.raw) == null
                    ) {
                        throw error
                    }
                    localMealPlanDao.updateSyncStatus(id.raw, SyncStatus.DELETED_PENDING.name)
                    replaceShown(id, null)
                    syncScheduler?.scheduleDiarySync()
                    Unit
                }
        }

    /** Возвращает причину, по которой отправку стоит повторить позже. */
    private suspend fun sendUpdate(cached: LocalMealPlanWithItems): Throwable? {
        val key = cached.plan.pendingKey ?: IdempotencyKey.generate().raw
        val sent = remoteDataSource.updateMealPlan(cached.toDomain(), idempotencyKey = key)
        val error = sent.exceptionOrNull()
        if (error is CancellationException) throw error
        if (error is DomainError.NetworkUnavailable) return error
        // Пока шла отправка, план могли изменить ещё раз: новое изменение остаётся в очереди.
        val current = localMealPlanDao.getPlanWithItems(cached.plan.id)
        if (current?.plan?.pendingKey != cached.plan.pendingKey) return null
        val saved = sent.getOrNull()
        if (saved != null) {
            cachePlan(saved)
        } else {
            // Сервер отверг изменение: повторять нечего, дальше действует его версия.
            localMealPlanDao.updateSyncStatus(cached.plan.id, SyncStatus.FAILED.name)
        }
        return null
    }

    private suspend fun sendCreation(cached: LocalMealPlanWithItems): Throwable? {
        val localId = MealPlanTemplateId(cached.plan.id)
        val sent = cached.toDomain()
        val key = cached.plan.pendingKey ?: IdempotencyKey.generate().raw
        val result = remoteDataSource.createMealPlan(sent, idempotencyKey = key)
        val error = result.exceptionOrNull()
        if (error is CancellationException) throw error
        if (error is DomainError.NetworkUnavailable) return error
        val created = result.getOrNull()
        if (created == null) {
            // Отвергнутый план остаётся на устройстве с пометкой, чтобы не пропасть молча.
            localMealPlanDao.updateSyncStatus(localId.raw, SyncStatus.FAILED.name)
            return null
        }
        val current = localMealPlanDao.getPlanWithItems(localId.raw)?.toDomain()
        localMealPlanDao.deleteById(localId.raw)
        if (current == null) {
            // Пока шла отправка, план удалили на устройстве.
            replaceShown(localId, null)
            cachePlan(created)
            return deleteMealPlan(created.id).exceptionOrNull()
        }
        replaceShown(localId, created.id)
        if (current.copy(isPendingSync = false) == sent.copy(isPendingSync = false)) {
            cachePlan(created)
        } else {
            // План успели изменить после отправки: изменения идут следом уже под серверным номером.
            updateMealPlan(current.withId(created.id).copy(version = created.version)).onFailure { return it }
        }
        return null
    }

    private suspend fun createdOffline(criteria: MealPlanSearchCriteria): List<MealPlanTemplate> {
        if (!criteria.pageToken.isNullOrBlank() || criteria.visibility == ContentVisibility.PUBLIC) return emptyList()
        return observeCachedMealPlans().first().filter {
            it.id.isLocalOnly && (criteria.query.isBlank() || it.title.contains(criteria.query.trim(), ignoreCase = true))
        }
    }

    private suspend fun pendingKeyOf(id: MealPlanTemplateId): String =
        localMealPlanDao.getPlanWithItems(id.raw)?.plan?.pendingKey ?: IdempotencyKey.generate().raw

    /** Отметка «показывать в дневнике» переезжает на новый номер плана или снимается. */
    private suspend fun replaceShown(old: MealPlanTemplateId, new: MealPlanTemplateId?) {
        val repository = settings ?: return
        if (old !in repository.settings.value.shownMealPlanIds) return
        repository.update { current ->
            current.copy(shownMealPlanIds = current.shownMealPlanIds.mapNotNull { if (it == old) new else it })
        }
    }

    private fun MealPlanTemplate.withId(newId: MealPlanTemplateId): MealPlanTemplate = copy(
        id = newId,
        days = days.map { day -> day.copy(items = day.items.map { it.copy(planId = newId) }) },
    )

    private suspend fun keepPendingOrCache(remote: MealPlanTemplate): MealPlanTemplate? {
        val local = localMealPlanDao.getPlanWithItems(remote.id.raw)
        if (local?.plan?.syncStatus == SyncStatus.DELETED_PENDING.name) return null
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
