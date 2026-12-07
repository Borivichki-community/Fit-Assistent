package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.data.local.dao.AssignedPlanDao
import dev.andre.nutritionist.data.mapper.AssignedPlanEntityMapper.toDomain
import dev.andre.nutritionist.data.mapper.AssignedPlanEntityMapper.toEntity
import dev.andre.nutritionist.data.mapper.AssignedPlanEntityMapper.toItemEntities
import dev.andre.nutritionist.data.remote.CoachingRemoteDataSource
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.PlanAssignment
import dev.andre.nutritionist.domain.model.PlanAssignmentId
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.CoachPlanRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate

class CoachPlanRepositoryImpl(
    private val dao: AssignedPlanDao,
    private val remote: CoachingRemoteDataSource,
    private val dispatchers: CoroutineDispatchers,
) : CoachPlanRepository {

    override fun observeClientAssignments(studentId: UserId): Flow<List<PlanAssignment>> =
        dao.observe(studentId.raw)
            .map { stored -> stored.map { it.toDomain() } }
            .flowOn(dispatchers.io)

    override suspend fun refresh(userId: UserId): Result<List<PlanAssignment>> =
        remote.listAssignments().onSuccessStore { assignments ->
            val mine = assignments.filter { it.studentId == userId }
            mine.forEach { store(it) }
            dao.deleteMissing(userId.raw, mine.map { it.id.raw })
        }

    override suspend fun assign(
        linkId: CoachLinkId,
        planId: MealPlanTemplateId,
        note: String,
        suggestedStartDate: LocalDate?,
        dayOffsets: List<Int>,
        placeOnDate: Boolean,
    ): Result<PlanAssignment> = withContext(dispatchers.io) {
        remote.assign(linkId, planId, note, suggestedStartDate, dayOffsets, placeOnDate)
    }

    override suspend fun respond(
        assignmentId: PlanAssignmentId,
        accept: Boolean,
        startDate: LocalDate?,
    ): Result<PlanAssignment> = remote.respond(assignmentId, accept, startDate).onSuccessStore { store(it) }

    override suspend fun cancel(assignmentId: PlanAssignmentId): Result<PlanAssignment> =
        withContext(dispatchers.io) { remote.cancel(assignmentId) }

    override suspend fun markDayApplied(
        assignmentId: PlanAssignmentId,
        dayNumber: Int,
    ) = withContext(dispatchers.io) {
        val stored = dao.get(assignmentId.raw) ?: return@withContext
        val days = stored.appliedDays.split(",").mapNotNull { it.toIntOrNull() }.toSortedDays(dayNumber)
        dao.setAppliedDays(assignmentId.raw, days)
    }

    private suspend fun store(assignment: PlanAssignment) {
        dao.save(assignment.toEntity(), assignment.toItemEntities())
    }

    /** Ошибка записи на устройство — это ошибка операции: иначе экран показал бы несохранённые данные. */
    private suspend fun <T> Result<T>.onSuccessStore(save: suspend (T) -> Unit): Result<T> =
        withContext(dispatchers.io) {
            fold(
                onSuccess = { value ->
                    runCatching {
                        save(value)
                        value
                    }.onFailure { if (it is CancellationException) throw it }
                },
                onFailure = { Result.failure(it) },
            )
        }

    private fun List<Int>.toSortedDays(added: Int): String = (this + added).distinct().sorted().joinToString(",")
}
