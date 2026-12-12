package dev.andre.nutritionist.diary.grpc

import dev.andre.nutritionist.diary.service.WorkoutSet
import dev.andre.nutritionist.diary.service.WorkoutEntry
import dev.andre.nutritionist.diary.service.WorkoutService
import com.budgetntr.proto.diary.v1.WorkoutSetProto
import com.budgetntr.proto.diary.v1.WorkoutEntryProto
import com.budgetntr.proto.diary.v1.ListWorkoutsResponse
import com.budgetntr.proto.diary.v1.ListWorkoutsRequest
import com.budgetntr.proto.diary.v1.DeleteWorkoutResponse
import com.budgetntr.proto.diary.v1.DeleteWorkoutRequest
import com.budgetntr.proto.diary.v1.SaveWorkoutRequest
import com.budgetntr.proto.diary.v1.AddEntryRequest
import com.budgetntr.proto.diary.v1.AddEntryResponse
import com.budgetntr.proto.diary.v1.DeleteMealRequest
import com.budgetntr.proto.diary.v1.DeleteMealResponse
import com.budgetntr.proto.diary.v1.DiaryServiceGrpc
import com.budgetntr.proto.diary.v1.DiaryServiceGrpcKt
import com.budgetntr.proto.diary.v1.GetDailyEntriesRequest
import com.budgetntr.proto.diary.v1.GetDailyEntriesResponse
import com.budgetntr.proto.diary.v1.GetRangeRequest
import com.budgetntr.proto.diary.v1.GetRangeResponse
import com.budgetntr.proto.diary.v1.UpdateEntryRequest
import com.budgetntr.proto.diary.v1.UpdateEntryResponse
import dev.andre.nutritionist.diary.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.diary.domain.model.DiaryEntryId
import dev.andre.nutritionist.diary.domain.model.UserId
import dev.andre.nutritionist.diary.grpc.idempotency.IdempotencyService
import dev.andre.nutritionist.diary.grpc.idempotency.IdempotencyService.IdempotencyConflictException
import dev.andre.nutritionist.diary.grpc.idempotency.IdempotencyStore.IdempotencyScope
import dev.andre.nutritionist.diary.grpc.interceptor.DiaryRequestContextInterceptor
import dev.andre.nutritionist.diary.grpc.mapper.DiaryGrpcMapper
import dev.andre.nutritionist.diary.grpc.security.DiaryAuthContext
import dev.andre.nutritionist.diary.grpc.validation.DiaryRequestValidator
import dev.andre.nutritionist.diary.service.CoachAccessCacheService
import dev.andre.nutritionist.diary.service.DiaryService
import io.grpc.Status
import io.grpc.StatusException
import io.grpc.StatusRuntimeException
import io.grpc.kotlin.GrpcContextElement
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.slf4j.MDCContext
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.grpc.server.service.GrpcService
import java.time.DateTimeException
import java.util.UUID

@GrpcService
class DiaryGrpcService(
    private val diaryService: DiaryService,
    private val coachAccessCacheService: CoachAccessCacheService,
    private val idempotency: IdempotencyService,
    private val mapper: DiaryGrpcMapper,
    private val validator: DiaryRequestValidator,
    private val dispatchers: CoroutineDispatchers,
    private val workouts: WorkoutService? = null,
) : DiaryServiceGrpcKt.DiaryServiceCoroutineImplBase() {
    private val logger = LoggerFactory.getLogger(DiaryGrpcService::class.java)

    override suspend fun addEntry(request: AddEntryRequest): AddEntryResponse {
        val userId = DiaryRequestContextInterceptor.currentUserId()
        val key = DiaryRequestContextInterceptor.currentKey()
        val traceparent = DiaryRequestContextInterceptor.currentTraceparent()
        return execute(userId, traceparent) {
            validator.validate(request)
            val ownerId = resolveTargetUserId(userId, request.hasTargetUserId(), request.targetUserId)
            authorizeTargetDiaryWrite(userId, ownerId)
            val scope = IdempotencyScope(userId, DiaryServiceGrpc.getAddEntryMethod().fullMethodName, key)
            val response =
                idempotency.execute(scope, request.toByteArray()) {
                    val entry = diaryService.addEntry(mapper.toCommand(request, ownerId, key), traceparent)
                    AddEntryResponse
                        .newBuilder()
                        .setEntry(mapper.toProto(entry))
                        .build()
                        .toByteArray()
                }
            AddEntryResponse.parseFrom(response)
        }
    }

    override suspend fun updateEntry(request: UpdateEntryRequest): UpdateEntryResponse {
        val userId = DiaryRequestContextInterceptor.currentUserId()
        val key = DiaryRequestContextInterceptor.currentKey()
        val traceparent = DiaryRequestContextInterceptor.currentTraceparent()
        return execute(userId, traceparent) {
            validator.validate(request)
            val ownerId = resolveTargetUserId(userId, request.hasTargetUserId(), request.targetUserId)
            authorizeTargetDiaryWrite(userId, ownerId)
            val scope = IdempotencyScope(userId, DiaryServiceGrpc.getUpdateEntryMethod().fullMethodName, key)
            val response =
                idempotency.execute(scope, request.toByteArray()) {
                    val entry = diaryService.updateEntry(mapper.toUpdateCommand(request, ownerId))
                    UpdateEntryResponse
                        .newBuilder()
                        .setEntry(mapper.toProto(entry))
                        .build()
                        .toByteArray()
                }
            UpdateEntryResponse.parseFrom(response)
        }
    }

    override suspend fun deleteMeal(request: DeleteMealRequest): DeleteMealResponse {
        val userId = DiaryRequestContextInterceptor.currentUserId()
        val key = DiaryRequestContextInterceptor.currentKey()
        val traceparent = DiaryRequestContextInterceptor.currentTraceparent()
        return execute(userId, traceparent) {
            validator.validate(request)
            val ownerId = resolveTargetUserId(userId, request.hasTargetUserId(), request.targetUserId)
            authorizeTargetDiaryWrite(userId, ownerId)
            val scope = IdempotencyScope(userId, DiaryServiceGrpc.getDeleteMealMethod().fullMethodName, key)
            val response =
                idempotency.execute(scope, request.toByteArray()) {
                    diaryService.deleteMeal(ownerId, DiaryEntryId(UUID.fromString(request.entryId)))
                    DeleteMealResponse.getDefaultInstance().toByteArray()
                }
            DeleteMealResponse.parseFrom(response)
        }
    }

    override suspend fun getDailyEntries(request: GetDailyEntriesRequest): GetDailyEntriesResponse {
        val currentUserId = DiaryRequestContextInterceptor.currentUserId()
        val authContext = DiaryRequestContextInterceptor.currentAuthContext()
        val traceparent = DiaryRequestContextInterceptor.currentTraceparent()
        return execute(currentUserId, traceparent) {
            val targetUserId = resolveTargetUserId(currentUserId, request.hasTargetUserId(), request.targetUserId)
            authorizeTargetDiaryRead(currentUserId, targetUserId, authContext)
            val (from, until) = mapper.dateBounds(request.date, request.date, request.timeZone)
            val day = diaryService.getDay(targetUserId, from, until)
            GetDailyEntriesResponse
                .newBuilder()
                .addAllEntries(day.entries.map(mapper::toProto))
                .setDailyTotal(mapper.toProto(day.dailyTotal))
                .addAllMealTotals(day.mealTotals.map(mapper::toProto))
                .build()
        }
    }

    override suspend fun getRange(request: GetRangeRequest): GetRangeResponse {
        val currentUserId = DiaryRequestContextInterceptor.currentUserId()
        val authContext = DiaryRequestContextInterceptor.currentAuthContext()
        val traceparent = DiaryRequestContextInterceptor.currentTraceparent()
        return execute(currentUserId, traceparent) {
            val targetUserId = resolveTargetUserId(currentUserId, request.hasTargetUserId(), request.targetUserId)
            authorizeTargetDiaryRead(currentUserId, targetUserId, authContext)
            val (from, until) = mapper.dateBounds(request.startDate, request.endDate, request.timeZone)
            GetRangeResponse
                .newBuilder()
                .addAllEntries(diaryService.getRange(targetUserId, from, until).map(mapper::toProto))
                .build()
        }
    }

    private fun requireWorkouts(): WorkoutService =
        workouts ?: throw Status.UNIMPLEMENTED.withDescription("Workouts are not available").asRuntimeException()

    override suspend fun saveWorkout(request: SaveWorkoutRequest): WorkoutEntryProto {
        val userId = DiaryRequestContextInterceptor.currentUserId()
        return execute(userId, DiaryRequestContextInterceptor.currentTraceparent()) {
            val ownerId = resolveTargetUserId(userId, request.hasTargetUserId(), request.targetUserId)
            authorizeTargetDiaryWrite(userId, ownerId)
            requireWorkouts().save(request.entry.toWorkout(ownerId)).toProto()
        }
    }

    override suspend fun deleteWorkout(request: DeleteWorkoutRequest): DeleteWorkoutResponse {
        val userId = DiaryRequestContextInterceptor.currentUserId()
        return execute(userId, DiaryRequestContextInterceptor.currentTraceparent()) {
            val ownerId = resolveTargetUserId(userId, request.hasTargetUserId(), request.targetUserId)
            authorizeTargetDiaryWrite(userId, ownerId)
            requireWorkouts().delete(ownerId, UUID.fromString(request.entryId))
            DeleteWorkoutResponse.getDefaultInstance()
        }
    }

    override suspend fun listWorkouts(request: ListWorkoutsRequest): ListWorkoutsResponse {
        val currentUserId = DiaryRequestContextInterceptor.currentUserId()
        val authContext = DiaryRequestContextInterceptor.currentAuthContext()
        return execute(currentUserId, DiaryRequestContextInterceptor.currentTraceparent()) {
            val targetUserId = resolveTargetUserId(currentUserId, request.hasTargetUserId(), request.targetUserId)
            authorizeTargetDiaryRead(currentUserId, targetUserId, authContext)
            val entries =
                requireWorkouts().list(targetUserId, java.time.LocalDate.parse(request.startDate), java.time.LocalDate.parse(request.endDate))
            ListWorkoutsResponse.newBuilder().addAllEntries(entries.map { it.toProto() }).build()
        }
    }

    private fun WorkoutEntryProto.toWorkout(owner: UserId): WorkoutEntry =
        WorkoutEntry(
            id = UUID.fromString(id),
            userId = owner.raw,
            day = java.time.LocalDate.parse(day),
            name = name,
            minutes = minutes,
            caloriesBurned = caloriesBurned,
            cardId = cardId.takeIf { it.isNotBlank() }?.let(UUID::fromString),
            sets = setsList.map { WorkoutSet(it.reps, it.weightKg) },
            source = source,
            updatedAt = java.time.Instant.now(),
        )

    private fun WorkoutEntry.toProto(): WorkoutEntryProto =
        WorkoutEntryProto
            .newBuilder()
            .setId(id.toString())
            .setDay(day.toString())
            .setName(name)
            .setMinutes(minutes)
            .setCaloriesBurned(caloriesBurned)
            .setCardId(cardId?.toString().orEmpty())
            .addAllSets(sets.map { WorkoutSetProto.newBuilder().setReps(it.reps).setWeightKg(it.weightKg).build() })
            .setSource(source)
            .setUpdatedAtMs(updatedAt.toEpochMilli())
            .build()

    private fun resolveTargetUserId(
        currentUserId: UserId,
        hasTargetUserId: Boolean,
        rawTargetUserId: String,
    ): UserId {
        if (!hasTargetUserId || rawTargetUserId.isBlank()) {
            return currentUserId
        }
        val normalized = rawTargetUserId.trim()
        require(normalized.length <= 64 && !normalized.contains(':') && !normalized.any(Char::isWhitespace)) {
            "Invalid target_user_id"
        }
        return UserId(normalized)
    }

    private suspend fun authorizeTargetDiaryRead(
        currentUserId: UserId,
        targetUserId: UserId,
        authContext: DiaryAuthContext,
    ) {
        if (targetUserId == currentUserId || authContext.isAdmin) {
            return
        }
        val hasAccess = coachAccessCacheService.hasCoachAccess(currentUserId.raw, targetUserId.raw)
        if (!hasAccess) {
            throw Status.PERMISSION_DENIED
                .withDescription("Coach access denied for target user diary")
                .asRuntimeException()
        }
    }

    /** Чужой дневник меняет только тренер с доступом; отозванный доступ действует сразу, без кэша. */
    private suspend fun authorizeTargetDiaryWrite(
        currentUserId: UserId,
        targetUserId: UserId,
    ) {
        if (targetUserId == currentUserId) {
            return
        }
        if (!coachAccessCacheService.confirmCoachAccess(currentUserId.raw, targetUserId.raw)) {
            throw Status.PERMISSION_DENIED
                .withDescription("Coach access denied for target user diary")
                .asRuntimeException()
        }
    }

    private suspend fun <T> execute(
        userId: UserId,
        traceparent: String?,
        operation: suspend () -> T,
    ): T {
        val mdc =
            buildMap {
                put("userId", userId.raw)
                traceparent?.let { put("traceparent", it) }
            }
        return withContext(dispatchers.io + GrpcContextElement.current() + MDCContext(mdc)) {
            try {
                operation()
            } catch (error: CancellationException) {
                throw error
            } catch (error: StatusException) {
                throw error
            } catch (error: StatusRuntimeException) {
                throw error
            } catch (error: SecurityException) {
                throw Status.PERMISSION_DENIED.withDescription(error.message).asRuntimeException()
            } catch (error: IdempotencyConflictException) {
                throw Status.ALREADY_EXISTS.withDescription(error.message).asRuntimeException()
            } catch (error: DataIntegrityViolationException) {
                throw Status.ALREADY_EXISTS.withDescription("Diary entry or creation key already exists").asRuntimeException()
            } catch (error: NoSuchElementException) {
                throw Status.NOT_FOUND.withDescription(error.message).asRuntimeException()
            } catch (error: ArithmeticException) {
                throw Status.RESOURCE_EXHAUSTED.withDescription("Nutrition total exceeds supported range").asRuntimeException()
            } catch (error: IllegalArgumentException) {
                throw Status.INVALID_ARGUMENT.withDescription(error.message).asRuntimeException()
            } catch (error: DateTimeException) {
                throw Status.INVALID_ARGUMENT.withDescription("Invalid date or time zone").asRuntimeException()
            } catch (error: Exception) {
                logger.error("Diary request failed", error)
                throw Status.INTERNAL.withDescription("Diary request failed").asRuntimeException()
            }
        }
    }
}
