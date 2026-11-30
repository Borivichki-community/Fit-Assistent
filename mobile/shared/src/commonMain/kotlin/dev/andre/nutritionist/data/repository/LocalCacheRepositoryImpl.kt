package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.data.local.dao.AssignedPlanDao
import dev.andre.nutritionist.data.local.dao.CatalogSearchHistoryDao
import dev.andre.nutritionist.data.local.dao.DeviceProductDao
import dev.andre.nutritionist.data.local.dao.LocalMealPlanDao
import dev.andre.nutritionist.data.local.dao.LocalRecipeDao
import dev.andre.nutritionist.data.local.dao.ProgressDao
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.LocalCacheRepository
import dev.andre.nutritionist.domain.repository.PlatformCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext

class LocalCacheRepositoryImpl(
    private val searchHistoryDao: CatalogSearchHistoryDao,
    private val localRecipeDao: LocalRecipeDao,
    private val localMealPlanDao: LocalMealPlanDao,
    private val assignedPlanDao: AssignedPlanDao,
    private val dispatchers: CoroutineDispatchers,
    private val platformCache: PlatformCache? = null,
    private val deviceProductDao: DeviceProductDao? = null,
    private val progressDao: ProgressDao? = null,
) : LocalCacheRepository {

    override suspend fun clear(userId: UserId): Result<Unit> = withContext(dispatchers.io) {
        runCatching {
            searchHistoryDao.clear(userId.raw)
            localRecipeDao.deleteSyncedOfOthers(userId.raw)
            localMealPlanDao.deleteSyncedOfOthers(userId.raw)
            assignedPlanDao.deleteOfOthers(userId.raw)
            deviceProductDao?.deleteSyncedOfOthers(userId.raw)
            progressDao?.deleteSyncedOfOthers(userId.raw)
            platformCache?.clear()
            Unit
        }.onFailure { if (it is CancellationException) throw it }
    }
}
