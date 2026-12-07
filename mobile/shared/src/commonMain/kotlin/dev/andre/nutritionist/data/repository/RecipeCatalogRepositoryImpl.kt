package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.model.RecipeAuthorType
import dev.andre.nutritionist.data.local.dao.LocalRecipeDao
import dev.andre.nutritionist.data.mapper.RecipeEntityMapper.toDomain
import dev.andre.nutritionist.data.mapper.RecipeEntityMapper.toEntity
import dev.andre.nutritionist.data.remote.RecipeRemoteDataSource
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.PagedResult
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.RecipeSearchCriteria
import dev.andre.nutritionist.domain.model.SyncStatus
import dev.andre.nutritionist.domain.model.hasSameContentAs
import dev.andre.nutritionist.domain.repository.RecipeCatalogRepository
import dev.andre.nutritionist.domain.sync.SyncScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import dev.andre.nutritionist.domain.model.UserId

class RecipeCatalogRepositoryImpl(
    private val localRecipeDao: LocalRecipeDao,
    private val remoteDataSource: RecipeRemoteDataSource,
    private val dispatchers: CoroutineDispatchers,
    private val syncScheduler: SyncScheduler? = null,
    private val userIdProvider: UserIdProvider? = null,
    private val pricer: RecipePricer? = null,
) : RecipeCatalogRepository {

    private suspend fun priced(recipe: Recipe): Recipe = pricer?.price(recipe) ?: recipe

    /** Кэш рецептов на устройстве общий; чужие личные рецепты другому аккаунту не показываются. */
    private fun Recipe.isVisibleToSession(): Boolean {
        val users = userIdProvider ?: return true
        return visibility == ContentVisibility.PUBLIC || authorType == RecipeAuthorType.SYSTEM ||
            authorId == null || authorId == users.getUserId()
    }

    override fun observeMyRecipes(): Flow<List<Recipe>> =
        localRecipeDao.observeMyRecipes()
            .distinctUntilChanged()
            .map { entities -> entities.map { it.toDomain() }.filter { it.isVisibleToSession() } }
            .flowOn(dispatchers.io)

    override fun observeCachedRecipes(): Flow<List<Recipe>> =
        localRecipeDao.observeAllActive()
            .map { recipes -> recipes.map { it.toDomain() }.filter { it.isVisibleToSession() } }
            .flowOn(dispatchers.io)

    override suspend fun searchPublicRecipes(criteria: RecipeSearchCriteria): Result<PagedResult<Recipe>> =
        withContext(dispatchers.io) {
            remoteDataSource.searchRecipes(criteria)
                .map { page -> pricer?.let { page.copy(items = it.price(page.items)) } ?: page }
                .onSuccess { page ->
                    page.items.forEach { recipe ->
                        cacheSyncedRecipePreservingPending(recipe)
                    }
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                }
        }

    override suspend fun getRecipeById(id: RecipeId): Result<Recipe> =
        withContext(dispatchers.io) {
            val local = localRecipeDao.getRecipeWithIngredients(id.raw)
            if (local != null && local.recipe.syncStatus == SyncStatus.PENDING.name) {
                return@withContext Result.success(priced(local.toDomain()))
            }

            // Рецепт, уже лежащий на устройстве, не ждёт молчащий сервер дольше пары секунд.
            val remoteRecipe = if (local != null) {
                sendWithoutWaiting { remoteDataSource.getRecipe(id) }
            } else {
                remoteDataSource.getRecipe(id)
            }
            remoteRecipe
                .map { remote -> priced(remote) }
                .onSuccess { remote ->
                    cacheSyncedRecipePreservingPending(remote)
                }
                .recoverCatching { error ->
                    if (error is CancellationException) throw error
                    if (local != null) {
                        priced(local.toDomain())
                    } else {
                        throw error
                    }
                }
        }

    override suspend fun saveRecipe(recipe: Recipe): Result<Recipe> =
        saveRecipe(recipe, create = recipe.version == 0L)

    override suspend fun saveRecipe(recipe: Recipe, create: Boolean): Result<Recipe> =
        withContext(dispatchers.io) {
            val identified = if (recipe.id.raw.isBlank()) recipe.copy(id = RecipeId.generate()) else recipe
            val now = Clock.System.now()
            val effectiveUpdatedAt = now
            val existing = localRecipeDao.getRecipeWithIngredients(identified.id.raw)
            val pending = existing?.takeIf { it.recipe.syncStatus == SyncStatus.PENDING.name }?.toDomain()
            val retryingSameSave = pending?.copy(updatedAt = null) == identified.copy(updatedAt = null)
            val idempotencyKey = existing?.recipe?.idempotencyKey?.takeIf { retryingSameSave }
                ?: IdempotencyKey.generate().raw

            // Изменённый рецепт снимается с публикации; на сервере действует то же правило.
            val before = existing?.toDomain()
            val isChangedPublication = !create && before?.visibility == ContentVisibility.PUBLIC &&
                !before.hasSameContentAs(identified)
            val pendingRecipe = identified.copy(
                updatedAt = effectiveUpdatedAt,
                visibility = if (isChangedPublication) ContentVisibility.PRIVATE else identified.visibility,
            )
            localRecipeDao.upsertRecipeWithIngredients(
                recipe = pendingRecipe.toEntity(
                    syncStatus = SyncStatus.PENDING,
                    idempotencyKey = idempotencyKey,
                    isDeleted = false,
                    now = effectiveUpdatedAt,
                ),
                ingredients = pendingRecipe.ingredients.map { it.toEntity(pendingRecipe.id.raw) },
            )

            val remoteResult = sendWithoutWaiting {
                if (create) {
                    remoteDataSource.createRecipe(pendingRecipe, idempotencyKey = idempotencyKey)
                } else {
                    remoteDataSource.updateRecipe(pendingRecipe, idempotencyKey = idempotencyKey)
                }
            }

            remoteResult.fold(
                onSuccess = { serverRecipe ->
                    if (serverRecipe.id != pendingRecipe.id) {
                        localRecipeDao.hardDeleteById(pendingRecipe.id.raw)
                    }
                    localRecipeDao.upsertRecipeWithIngredients(
                        recipe = serverRecipe.toEntity(
                            syncStatus = SyncStatus.SYNCED,
                            idempotencyKey = idempotencyKey,
                            isDeleted = false,
                            now = serverRecipe.updatedAt ?: now,
                        ),
                        ingredients = serverRecipe.ingredients.map { it.toEntity(serverRecipe.id.raw) },
                    )
                    Result.success(serverRecipe)
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    syncScheduler?.scheduleDiarySync()
                    Result.success(pendingRecipe)
                },
            )
        }

    override suspend fun syncPendingRecipes(userId: UserId): Result<Map<RecipeId, RecipeId>> =
        withContext(dispatchers.io) {
            val renamed = mutableMapOf<RecipeId, RecipeId>() // mutable by design: collected while sending
            for (entry in localRecipeDao.getPendingRecipes().filter { it.recipe.authorId == userId.raw }) {
                val local = entry.toDomain()
                val key = entry.recipe.idempotencyKey ?: IdempotencyKey.generate().raw
                // Изменение отправляется обновлением; неизвестный серверу рецепт создаётся.
                val updated = remoteDataSource.updateRecipe(local, idempotencyKey = key)
                val sent = if (updated.exceptionOrNull() is DomainError.NotFound) {
                    remoteDataSource.createRecipe(local, idempotencyKey = IdempotencyKey.generate().raw)
                } else {
                    updated
                }
                val error = sent.exceptionOrNull()
                if (error is CancellationException) throw error
                if (error is DomainError.NetworkUnavailable) return@withContext Result.failure(error)
                val saved = sent.getOrNull()
                if (saved == null) {
                    localRecipeDao.updateSyncStatus(entry.recipe.id, SyncStatus.FAILED.name)
                    continue
                }
                if (saved.id != local.id) {
                    localRecipeDao.hardDeleteById(local.id.raw)
                    renamed[local.id] = saved.id
                }
                localRecipeDao.upsertRecipeWithIngredients(
                    recipe = saved.toEntity(
                        syncStatus = SyncStatus.SYNCED,
                        idempotencyKey = key,
                        isDeleted = false,
                        now = saved.updatedAt ?: Clock.System.now(),
                    ),
                    ingredients = saved.ingredients.map { it.toEntity(saved.id.raw) },
                )
            }
            for (entity in localRecipeDao.getPendingDeletedRecipes().filter { it.authorId == userId.raw }) {
                val key = entity.idempotencyKey ?: IdempotencyKey.generate().raw
                val error = remoteDataSource.deleteRecipe(RecipeId(entity.id), idempotencyKey = key)
                    .exceptionOrNull()
                if (error is CancellationException) throw error
                if (error is DomainError.NetworkUnavailable) return@withContext Result.failure(error)
                if (error == null || error is DomainError.NotFound) localRecipeDao.hardDeleteById(entity.id)
            }
            Result.success(renamed.toMap())
        }

    override suspend fun deleteRecipe(id: RecipeId): Result<Unit> =
        withContext(dispatchers.io) {
            val nowMs = Clock.System.now().toEpochMilliseconds()
            val existing = localRecipeDao.getRawById(id.raw)
            val idempotencyKey = existing?.idempotencyKey ?: IdempotencyKey.generate().raw

            localRecipeDao.markDeleted(
                id = id.raw,
                status = SyncStatus.PENDING.name,
                updatedAt = nowMs,
            )

            sendWithoutWaiting { remoteDataSource.deleteRecipe(id, idempotencyKey = idempotencyKey) }
                .fold(
                    onSuccess = {
                        localRecipeDao.hardDeleteById(id.raw)
                        Result.success(Unit)
                    },
                    onFailure = { error ->
                        if (error is CancellationException) throw error
                        if (error is DomainError.NetworkUnavailable) {
                            syncScheduler?.scheduleDiarySync()
                            Result.success(Unit)
                        } else {
                            Result.failure(error)
                        }
                    },
                )
        }

    override suspend fun forkRecipe(originId: RecipeId, newTitle: String?): Result<Recipe> =
        withContext(dispatchers.io) {
            val idempotencyKey = IdempotencyKey.generate().raw
            remoteDataSource.forkRecipe(originId, newTitle, idempotencyKey = idempotencyKey)
                .onSuccess { forked ->
                    localRecipeDao.upsertRecipeWithIngredients(
                        recipe = forked.toEntity(
                            syncStatus = SyncStatus.SYNCED,
                            idempotencyKey = idempotencyKey,
                            isDeleted = false,
                        ),
                        ingredients = forked.ingredients.map { it.toEntity(forked.id.raw) },
                    )
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                }
        }

    override suspend fun publishRecipe(id: RecipeId, visibility: ContentVisibility): Result<Recipe> =
        withContext(dispatchers.io) {
            val idempotencyKey = IdempotencyKey.generate().raw
            remoteDataSource.publishRecipe(id, visibility, idempotencyKey = idempotencyKey)
                .onSuccess { published ->
                    localRecipeDao.upsertRecipeWithIngredients(
                        recipe = published.toEntity(
                            syncStatus = SyncStatus.SYNCED,
                            idempotencyKey = idempotencyKey,
                            isDeleted = false,
                        ),
                        ingredients = published.ingredients.map { it.toEntity(published.id.raw) },
                    )
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                }
        }

    private suspend fun cacheSyncedRecipePreservingPending(recipe: Recipe) {
        val existing = localRecipeDao.getRawById(recipe.id.raw)
        if (existing?.syncStatus == SyncStatus.PENDING.name) {
            return
        }
        val key = existing?.idempotencyKey ?: IdempotencyKey.generate().raw
        // Ответ без состава не стирает состав той же редакции, уже лежащий на устройстве.
        val isSameEdition = existing?.updatedAtEpochMs == recipe.updatedAt?.toEpochMilliseconds()
        val kept = if (recipe.ingredients.isEmpty() && isSameEdition) {
            localRecipeDao.getRecipeWithIngredients(recipe.id.raw)?.ingredients
        } else {
            null
        }
        localRecipeDao.upsertRecipeWithIngredients(
            recipe = recipe.toEntity(
                syncStatus = SyncStatus.SYNCED,
                idempotencyKey = key,
                isDeleted = false,
            ),
            ingredients = kept ?: recipe.ingredients.map { it.toEntity(recipe.id.raw) },
        )
    }
}
