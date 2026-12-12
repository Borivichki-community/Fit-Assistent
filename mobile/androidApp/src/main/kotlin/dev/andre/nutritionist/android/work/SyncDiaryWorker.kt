package dev.andre.nutritionist.android.work

import android.content.Context
import dev.andre.nutritionist.core.journal.EventJournal
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkerParameters
import dev.andre.nutritionist.data.local.dao.MealRecordDao
import dev.andre.nutritionist.data.local.entity.MealRecordEntity
import dev.andre.nutritionist.data.remote.DiaryRemoteDataSource
import dev.andre.nutritionist.data.repository.deletePendingRecord
import dev.andre.nutritionist.data.repository.pushPendingEntity
import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.SyncStatus
import dev.andre.nutritionist.domain.repository.ProfileRepository
import dev.andre.nutritionist.domain.repository.ProgressRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.concurrent.TimeUnit
import dev.andre.nutritionist.domain.repository.MealPlanRepository
import dev.andre.nutritionist.domain.repository.PhotoRepository
import dev.andre.nutritionist.domain.repository.SocialRepository
import dev.andre.nutritionist.domain.repository.ErrorReportRepository
import dev.andre.nutritionist.domain.repository.CardMarkRepository
import dev.andre.nutritionist.domain.repository.ExerciseCardRepository
import dev.andre.nutritionist.domain.repository.CatalogRepository
import dev.andre.nutritionist.domain.repository.RecipeCatalogRepository
import dev.andre.nutritionist.domain.model.PhotoTarget

/**
 * Воркер фоновой синхронизации записей дневника (PENDING -> SYNCED / FAILED).
 * Повторно отправляет PENDING-записи в diary-service, сохраняя исходный idempotencyKey.
 */
class SyncDiaryWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params), KoinComponent {

    private val mealRecordDao: MealRecordDao by inject()
    private val diaryRemoteDataSource: DiaryRemoteDataSource by inject()
    private val dispatchers: CoroutineDispatchers by inject()
    private val userIdProvider: UserIdProvider by inject()
    private val profileRepository: ProfileRepository by inject()
    private val mealPlanRepository: MealPlanRepository by inject()
    private val photoRepository: PhotoRepository by inject()
    private val recipeCatalog: RecipeCatalogRepository by inject()
    private val socialRepository: SocialRepository by inject()
    private val errorReports: ErrorReportRepository by inject()
    private val cardMarks: CardMarkRepository by inject()
    // Карточки упражнений появились позже: без них в модуле синхронизация остального не ломается.
    private val exerciseCards: ExerciseCardRepository? by lazy { getKoin().getOrNull() }
    private val workouts: dev.andre.nutritionist.domain.repository.ExerciseRepository? by lazy { getKoin().getOrNull() }
    private val coachCovers: dev.andre.nutritionist.domain.repository.CoachCoverRepository? by lazy { getKoin().getOrNull() }
    private val catalog: CatalogRepository by inject()
    private val progress: ProgressRepository by inject()
    private val progressPhotos: dev.andre.nutritionist.domain.repository.ProgressPhotoRepository by inject()

    override suspend fun doWork(): Result {
        val result = try {
            synchronize()
        } catch (failure: CancellationException) {
            EventJournal.write("work", "SyncDiaryWorker cancelled attempt=$runAttemptCount")
            throw failure
        } catch (failure: Exception) {
            EventJournal.write("error", "SyncDiaryWorker failed on attempt $runAttemptCount: $failure")
            throw failure
        }
        val name = when (result) {
            is Result.Success -> "success"
            is Result.Retry -> "retry"
            is Result.Failure -> "failure"
            else -> "finished"
        }
        EventJournal.write("work", "SyncDiaryWorker $name attempt=$runAttemptCount")
        return result
    }

    private suspend fun synchronize(): Result {
        val diary = syncPendingEntries(
            mealRecordDao = mealRecordDao,
            diaryRemoteDataSource = diaryRemoteDataSource,
            dispatchers = dispatchers,
            userIdProvider = userIdProvider,
            runAttemptCount = runAttemptCount,
        )
        // Тем же запуском уходят профиль, планы, фото и видимость профиля, изменённые без связи.
        val userId = userIdProvider.getUserId() ?: return diary
        val profileSent = profileRepository.syncPendingProfile(userId).isSuccess
        // Продукты раньше планов, отметок и фото: все они ссылаются на карточку.
        val productsSent = catalog.syncPendingProducts(userId).isSuccess
        val plansSent = mealPlanRepository.syncPendingMealPlans(userId).isSuccess
        val avatarSent = photoRepository.syncPendingAvatar(userId).isSuccess
        val visibilitySent = socialRepository.syncPendingVisibility().isSuccess
        val reportsSent = errorReports.sendPending().isSuccess
        val progressSent = progress.syncPending(userId).isSuccess && progressPhotos.syncPending().isSuccess
        // Отметки не заставляют повторять запуск: без них ничего не теряется до следующей синхронизации.
        cardMarks.syncPending()
        exerciseCards?.syncPending()
        workouts?.syncPending()
        // Фон шапки тренера тоже не повторяет запуск: старый сервер его не принимает, пока не обновится.
        coachCovers?.syncPending(userId)
        // Сначала рецепты: фото несохранённого на сервере рецепта отправлять некуда.
        val recipes = recipeCatalog.syncPendingRecipes(userId)
        recipes.getOrNull()?.forEach { (from, to) ->
            photoRepository.movePendingCardPhoto(PhotoTarget.OfRecipe(from), PhotoTarget.OfRecipe(to))
        }
        val cardPhotosSent = photoRepository.syncPendingCardPhotos().isSuccess && recipes.isSuccess
        // Планы, изменённые, пока уходило остальное: новую задачу при политике KEEP не поставить.
        mealPlanRepository.syncPendingMealPlans(userId)
        val isEverythingSent = profileSent && productsSent && plansSent && avatarSent && visibilitySent &&
            reportsSent && cardPhotosSent && progressSent
        return if (!isEverythingSent && diary == Result.success() && runAttemptCount < MAX_RETRIES) {
            Result.retry()
        } else {
            diary
        }
    }

    companion object {
        const val MAX_RETRIES = 5
        const val BACKOFF_DELAY_SECONDS = 10L

        fun buildWorkRequest(): OneTimeWorkRequest {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            return OneTimeWorkRequestBuilder<SyncDiaryWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    BACKOFF_DELAY_SECONDS,
                    TimeUnit.SECONDS,
                )
                .build()
        }

        internal suspend fun syncPendingEntries(
            mealRecordDao: MealRecordDao,
            diaryRemoteDataSource: DiaryRemoteDataSource,
            dispatchers: CoroutineDispatchers,
            userIdProvider: UserIdProvider,
            runAttemptCount: Int,
        ): Result = withContext(dispatchers.io) {
            try {
                // Отправляются только записи вошедшего пользователя; чужие ждут входа своего владельца.
                val owner = userIdProvider.getUserId()?.raw ?: return@withContext Result.success()
                val attempted = mutableSetOf<MealRecordEntity>()
                val failedAdditions = mutableListOf<MealRecordEntity>()
                var hasFailedDeletions = false // mutable by design: накапливается за все проходы
                // Пока идёт отправка, пользователь может удалить или изменить ещё записи, а новая задача при
                // политике KEEP не ставится. Поэтому очередь перечитывается, пока в ней появляется новое.
                while (true) {
                    val additions = mealRecordDao.getPendingRecords(owner).filter(attempted::add)
                    val deletions = mealRecordDao.getPendingDeletedRecords(owner).filter(attempted::add)
                    if (additions.isEmpty() && deletions.isEmpty()) break

                    for (entity in additions) {
                        if (userIdProvider.getUserId()?.raw != owner) return@withContext Result.success()
                        val remoteResult = diaryRemoteDataSource.pushPendingEntity(mealRecordDao, owner, entity)
                        if (!remoteResult.isSuccess) {
                            val error = remoteResult.exceptionOrNull()
                            if (error is CancellationException) throw error
                            failedAdditions.add(entity)
                        }
                    }

                    for (entity in deletions) {
                        if (userIdProvider.getUserId()?.raw != owner) return@withContext Result.success()
                        val remoteResult = diaryRemoteDataSource.deletePendingRecord(entity.id)
                        if (remoteResult.isSuccess) {
                            mealRecordDao.deletePermanently(owner, entity.id)
                        } else {
                            val error = remoteResult.exceptionOrNull()
                            if (error is CancellationException) throw error
                            hasFailedDeletions = true
                        }
                    }
                }

                if (failedAdditions.isEmpty() && !hasFailedDeletions) {
                    return@withContext Result.success()
                }

                if (runAttemptCount >= MAX_RETRIES) {
                    // Удаления остаются в очереди: повторять их безопасно, следующий запуск отправит снова.
                    for (failed in failedAdditions) {
                        mealRecordDao.updateSyncStatus(owner, failed.id, SyncStatus.FAILED.name)
                    }
                    Result.failure()
                } else {
                    Result.retry()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (runAttemptCount >= MAX_RETRIES) {
                    Result.failure()
                } else {
                    Result.retry()
                }
            }
        }
    }
}
