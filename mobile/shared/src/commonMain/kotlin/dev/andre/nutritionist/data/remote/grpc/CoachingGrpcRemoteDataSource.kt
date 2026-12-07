package dev.andre.nutritionist.data.remote.grpc

import dev.andre.nutritionist.domain.model.CoachingEvent
import com.budgetntr.proto.recipe.v1.AssignMealPlanRequest
import com.budgetntr.proto.recipe.v1.CancelMealPlanAssignmentRequest
import com.budgetntr.proto.recipe.v1.EndCoachLinkRequest
import com.budgetntr.proto.recipe.v1.RequestCoachRequest
import com.budgetntr.proto.recipe.v1.RespondMealPlanAssignmentRequest
import com.budgetntr.proto.recipe.v1.SetClientTargetsRequest
import com.budgetntr.proto.recipe.v1.UpdateCoachLinkProgressRequest
import com.budgetntr.proto.recipe.v1.UpdateCoachLinkRequest
import dev.andre.nutritionist.data.mapper.CoachingDtoMapper.toDomain
import dev.andre.nutritionist.data.mapper.RecipeCatalogDtoMapper.toDomain
import dev.andre.nutritionist.data.remote.CoachingRemoteDataSource
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.ClientTargets
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.Entitlement
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.PlanAssignment
import dev.andre.nutritionist.domain.model.PlanAssignmentId
import dev.andre.nutritionist.domain.model.UserId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate

class CoachingGrpcRemoteDataSource(
    private val client: CoachingGrpcServiceClient,
    private val dispatchers: CoroutineDispatchers,
    private val errorMapper: (Throwable) -> DomainError,
) : CoachingRemoteDataSource {

    override suspend fun requestCoach(
        coachId: UserId,
        canViewDiary: Boolean,
    ): Result<CoachStudentLink> =
        call { client.requestCoach(RequestCoachRequest(coachId.raw, canViewDiary)).link.toDomain() }

    override suspend fun updateDiaryAccess(
        linkId: CoachLinkId,
        canViewDiary: Boolean,
    ): Result<CoachStudentLink> =
        call { client.updateCoachLink(UpdateCoachLinkRequest(linkId.raw, canViewDiary)).link.toDomain() }

    override suspend fun updateProgressAccess(
        linkId: CoachLinkId,
        canViewProgress: Boolean,
    ): Result<CoachStudentLink> =
        call { client.updateCoachLinkProgress(UpdateCoachLinkProgressRequest(linkId.raw, canViewProgress)).link.toDomain() }

    override suspend fun setClientTargets(
        clientId: UserId,
        calories: Int,
        proteinsGrams: Double,
        fatsGrams: Double,
        carbsGrams: Double,
    ): Result<ClientTargets> =
        call {
            client.setClientTargets(
                SetClientTargetsRequest(clientId.raw, calories, proteinsGrams, fatsGrams, carbsGrams),
            ).toDomain()
        }

    override suspend fun resetClientTargets(clientId: UserId): Result<ClientTargets> =
        call { client.setClientTargets(SetClientTargetsRequest(clientId = clientId.raw, reset = true)).toDomain() }

    override suspend fun endLink(linkId: CoachLinkId): Result<CoachStudentLink> =
        call { client.endCoachLink(EndCoachLinkRequest(linkId.raw)).link.toDomain() }

    override suspend fun assign(
        linkId: CoachLinkId,
        planId: MealPlanTemplateId,
        note: String,
        suggestedStartDate: LocalDate?,
        dayOffsets: List<Int>,
        placeOnDate: Boolean,
    ): Result<PlanAssignment> = call {
        val start = suggestedStartDate?.toString().orEmpty()
        val request = AssignMealPlanRequest(linkId.raw, planId.raw, note, start, dayOffsets, placeOnDate)
        client.assignMealPlan(request).assignment.toDomain()
    }

    override suspend fun respond(
        assignmentId: PlanAssignmentId,
        accept: Boolean,
        startDate: LocalDate?,
    ): Result<PlanAssignment> = call {
        val request = RespondMealPlanAssignmentRequest(assignmentId.raw, accept, startDate?.toString().orEmpty())
        client.respondMealPlanAssignment(request).assignment.toDomain()
    }

    override suspend fun cancel(assignmentId: PlanAssignmentId): Result<PlanAssignment> = call {
        client.cancelMealPlanAssignment(CancelMealPlanAssignmentRequest(assignmentId.raw)).assignment.toDomain()
    }

    override suspend fun listAssignments(): Result<List<PlanAssignment>> =
        call { client.listMealPlanAssignments().assignments.map { it.toDomain() } }

    override suspend fun listEntitlements(): Result<List<Entitlement>> =
        call { client.listMyEntitlements().entitlements.map { it.toDomain() } }

    override suspend fun listCoachingEvents(): Result<List<CoachingEvent>> =
        call { client.listCoachingEvents().events.map { it.toDomain() } }

    override suspend fun getClientTargets(clientId: UserId): Result<ClientTargets> =
        call { client.getClientTargets(clientId.raw).toDomain() }

    private suspend inline fun <T> call(crossinline block: suspend () -> T): Result<T> =
        withContext(dispatchers.io) {
            try {
                Result.success(block())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Throwable) {
                Result.failure(errorMapper(failure))
            }
        }
}
