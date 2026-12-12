package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.data.local.entity.isWaiting
import dev.andre.nutritionist.data.local.entity.PLAN_NOT_ON_SERVER
import dev.andre.nutritionist.data.local.dao.LocalMealPlanDao
import dev.andre.nutritionist.data.mapper.MealPlanEntityMapper.toDomain
import dev.andre.nutritionist.data.mapper.MealPlanEntityMapper.toEntity
import dev.andre.nutritionist.data.mapper.MealPlanEntityMapper.toItemEntities
import dev.andre.nutritionist.data.mapper.OldServerPlanMerge
import dev.andre.nutritionist.data.remote.RecipeRemoteDataSource
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.MealPlanSearchCriteria
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.PagedResult
import dev.andre.nutritionist.domain.model.SyncStatus
import dev.andre.nutritionist.domain.repository.MealPlanRepository
import kotlinx.coroutines.sync.withLock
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
                    page.copy(items = (createdOffline(criteria) + remote).distinctBy { it.id })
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
            if (local != null && local.plan.isWaiting) {
                return@withContext Result.success(local.toDomain())
            }
            remoteDataSource.getMealPlan(id)
                .map { plan -> cachePlan(plan) }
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

    /** Изменение сразу ложится на устройство и работает, а на сервер уходит следом. */
    override suspend fun saveMealPlan(plan: MealPlanTemplate): Result<MealPlanTemplate> =
        store(plan, isKnownOnServer = plan.version > 0L)

    override suspend fun updateMealPlan(plan: MealPlanTemplate): Result<MealPlanTemplate> =
        store(plan, isKnownOnServer = true)

    private suspend fun store(plan: MealPlanTemplate, isKnownOnServer: Boolean): Result<MealPlanTemplate> =
        withContext(dispatchers.io) {
            try {
                val local = localMealPlanDao.getPlanWithItems(plan.id.raw)?.plan
                val isOnServer = if (local == null) isKnownOnServer else local.syncStatus != PLAN_NOT_ON_SERVER
                val wasPublic = local?.visibility == ContentVisibility.PUBLIC.name
                val isPublic = plan.visibility == ContentVisibility.PUBLIC
                // Публикацию и снятие с неё проверяет сервер (пределы и права): сначала нужен его ответ.
                val changesPublication = if (local == null) isPublic else wasPublic != isPublic
                val key = IdempotencyKey.generate().raw
                Result.success(
                    if (changesPublication) publish(plan, isOnServer, key) else keepForLater(plan, isOnServer, key),
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Result.failure(failure)
            }
        }

    private suspend fun publish(plan: MealPlanTemplate, isOnServer: Boolean, key: String): MealPlanTemplate {
        val sent = if (isOnServer) {
            remoteDataSource.updateMealPlan(plan, idempotencyKey = key)
        } else {
            remoteDataSource.createMealPlan(plan, idempotencyKey = key)
        }
        val saved = sent.getOrElse { error ->
            // Без связи намерение запоминается и уходит вместе с остальными изменениями.
            if (error !is DomainError.NetworkUnavailable) throw error
            return keepForLater(plan, isOnServer, key)
        }
        if (saved.id != plan.id) {
            localMealPlanDao.deleteById(plan.id.raw)
            replaceShown(plan.id, saved.id)
        }
        return cachePlan(saved)
    }

    /** Отправка очереди идёт по одной: фоновая синхронизация и экран не шлют один план дважды. */
    private val syncLock = kotlinx.coroutines.sync.Mutex()

    override suspend fun syncPendingMealPlans(userId: UserId): Result<Unit> =
        withContext(dispatchers.io) { syncLock.withLock { sendQueue(userId) } }

    private suspend fun sendQueue(userId: UserId): Result<Unit> =
        run {
            val sent = mutableSetOf<Pair<String, String?>>() // mutable by design: что уже отправлялось
            // Пока идёт отправка, планы меняют снова: очередь перечитывается, пока в ней появляется новое.
            while (true) {
                val queued = localMealPlanDao.getPendingPlans(userId.raw)
                    .filter { sent.add(it.plan.id to it.plan.pendingKey) }
                if (queued.isEmpty()) break
                for (cached in queued) {
                    val isNew = cached.plan.syncStatus == PLAN_NOT_ON_SERVER
                    val failure = if (isNew) sendCreation(cached) else sendUpdate(cached)
                    if (failure != null) return@run Result.failure(failure)
                }
            }
            for (id in localMealPlanDao.getPendingDeletedIds(userId.raw)) {
                val key = IdempotencyKey.generate().raw
                val error = remoteDataSource.deleteMealPlan(MealPlanTemplateId(id), idempotencyKey = key)
                    .exceptionOrNull()
                if (error is CancellationException) throw error
                when (error) {
                    is DomainError.NetworkUnavailable -> return@run Result.failure(error)
                    null, is DomainError.NotFound -> localMealPlanDao.deleteById(id)
                    // Сервер не дал удалить: план снова виден, и пользователь может разобраться.
                    else -> localMealPlanDao.updateSyncStatus(id, SyncStatus.FAILED.name)
                }
            }
            Result.success(Unit)
        }

    /** Удалённый план сразу пропадает с экранов; сервер узнаёт об этом следом. */
    override suspend fun deleteMealPlan(id: MealPlanTemplateId): Result<Unit> =
        withContext(dispatchers.io) {
            val local = localMealPlanDao.getPlanWithItems(id.raw)?.plan
            if (local == null) {
                // Без сохранённой копии откладывать нечего: запись об удалении негде держать.
                return@withContext remoteDataSource.deleteMealPlan(id, IdempotencyKey.generate().raw)
                    .onSuccess { replaceShown(id, null) }
                    .onFailure { if (it is CancellationException) throw it }
            }
            try {
                if (local.syncStatus == PLAN_NOT_ON_SERVER) {
                    localMealPlanDao.deleteById(id.raw)
                } else {
                    localMealPlanDao.updateSyncStatus(id.raw, SyncStatus.DELETED_PENDING.name)
                    syncScheduler?.scheduleDiarySync()
                }
                replaceShown(id, null)
                Result.success(Unit)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Result.failure(failure)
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
        val key = cached.plan.pendingKey ?: IdempotencyKey.generate().raw
        val result = remoteDataSource.createMealPlan(cached.toDomain(), idempotencyKey = key)
        val error = result.exceptionOrNull()
        if (error is CancellationException) throw error
        if (error is DomainError.NetworkUnavailable) return error
        val created = result.getOrNull()
        if (created == null) {
            // Отвергнутый план остаётся на устройстве с пометкой, чтобы не пропасть молча.
            localMealPlanDao.updateSyncStatus(localId.raw, SyncStatus.FAILED.name)
            return null
        }
        val current = localMealPlanDao.getPlanWithItems(localId.raw)
        // Сервер прежней версии заводит план под своим номером.
        if (created.id != localId) {
            localMealPlanDao.deleteById(localId.raw)
            replaceShown(localId, created.id.takeIf { current != null })
        }
        when {
            current == null || current.plan.syncStatus == SyncStatus.DELETED_PENDING.name -> {
                // Пока шла отправка, план удалили на устройстве: удаление уходит следом.
                cachePlan(created)
                localMealPlanDao.updateSyncStatus(created.id.raw, SyncStatus.DELETED_PENDING.name)
            }
            // План успели изменить после отправки: изменение уходит следом уже как правка.
            current.plan.pendingKey != cached.plan.pendingKey -> keepForLater(
                current.toDomain().withId(created.id),
                isOnServer = true,
                key = current.plan.pendingKey ?: IdempotencyKey.generate().raw,
            )
            else -> cachePlan(created)
        }
        return null
    }

    private suspend fun createdOffline(criteria: MealPlanSearchCriteria): List<MealPlanTemplate> {
        if (!criteria.pageToken.isNullOrBlank() || criteria.visibility == ContentVisibility.PUBLIC) return emptyList()
        val unsent = localMealPlanDao.observeAllPlans().first()
            .filter { it.plan.syncStatus == PLAN_NOT_ON_SERVER }
            .mapTo(HashSet()) { MealPlanTemplateId(it.plan.id) }
        return observeCachedMealPlans().first().filter {
            it.id in unsent &&
                (criteria.query.isBlank() || it.title.contains(criteria.query.trim(), ignoreCase = true))
        }
    }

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
        if (local?.plan?.isWaiting == true) return local.toDomain()
        // Поиск отдаёт планы без блюд: сохранённые блюда им не стираются, их обновит чтение плана целиком.
        val saved = local?.toDomain()?.days.orEmpty()
        val kept = if (remote.days.isEmpty() && saved.isNotEmpty()) remote.copy(days = saved) else remote
        return cachePlan(kept)
    }

    private suspend fun keepForLater(plan: MealPlanTemplate, isOnServer: Boolean, key: String): MealPlanTemplate {
        val status = if (isOnServer) SyncStatus.PENDING.name else PLAN_NOT_ON_SERVER
        localMealPlanDao.upsertPlanWithItems(
            plan = plan.toEntity().copy(syncStatus = status, pendingKey = key),
            items = plan.toItemEntities(),
        )
        syncScheduler?.scheduleDiarySync()
        return plan.copy(isPendingSync = true)
    }

    /**
     * Кладёт серверную копию на устройство и возвращает то, что показывать на экране.
     * Сервер 1.3 не знает вида плана и упражнений: без поправки план упражнений превращался в план питания.
     */
    private suspend fun cachePlan(plan: MealPlanTemplate): MealPlanTemplate {
        val device = localMealPlanDao.getPlanWithItems(plan.id.raw)?.toDomain()
        val merged = OldServerPlanMerge.merge(remote = plan, device = device)
        localMealPlanDao.upsertPlanWithItems(
            plan = merged.toEntity(syncStatus = SyncStatus.SYNCED),
            items = merged.toItemEntities(),
        )
        return merged
    }
}
