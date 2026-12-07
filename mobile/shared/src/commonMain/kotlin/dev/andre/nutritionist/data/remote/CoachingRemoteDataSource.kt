package dev.andre.nutritionist.data.remote

import dev.andre.nutritionist.domain.model.CoachingEvent
import dev.andre.nutritionist.domain.model.ClientTargets
import dev.andre.nutritionist.domain.model.CoachLinkId
import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.Entitlement
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.PlanAssignment
import dev.andre.nutritionist.domain.model.PlanAssignmentId
import dev.andre.nutritionist.domain.model.UserId
import kotlinx.datetime.LocalDate

interface CoachingRemoteDataSource {
    suspend fun requestCoach(
        coachId: UserId,
        canViewDiary: Boolean,
    ): Result<CoachStudentLink>

    suspend fun updateDiaryAccess(
        linkId: CoachLinkId,
        canViewDiary: Boolean,
    ): Result<CoachStudentLink>

    suspend fun endLink(linkId: CoachLinkId): Result<CoachStudentLink>

    suspend fun updateProgressAccess(
        linkId: CoachLinkId,
        canViewProgress: Boolean,
    ): Result<CoachStudentLink> = Result.failure(UnsupportedOperationException())

    suspend fun setClientTargets(
        clientId: UserId,
        calories: Int,
        proteinsGrams: Double,
        fatsGrams: Double,
        carbsGrams: Double,
    ): Result<ClientTargets> = Result.failure(UnsupportedOperationException())

    suspend fun resetClientTargets(clientId: UserId): Result<ClientTargets> =
        Result.failure(UnsupportedOperationException())

    suspend fun assign(
        linkId: CoachLinkId,
        planId: MealPlanTemplateId,
        note: String,
        suggestedStartDate: LocalDate?,
        dayOffsets: List<Int> = emptyList(),
        /** true — план сразу ставится с даты старта, без согласия клиента. */
        placeOnDate: Boolean = false,
    ): Result<PlanAssignment>

    suspend fun respond(
        assignmentId: PlanAssignmentId,
        accept: Boolean,
        startDate: LocalDate?,
    ): Result<PlanAssignment>

    suspend fun cancel(assignmentId: PlanAssignmentId): Result<PlanAssignment>

    suspend fun listAssignments(): Result<List<PlanAssignment>>

    suspend fun listEntitlements(): Result<List<Entitlement>>

    suspend fun listCoachingEvents(): Result<List<CoachingEvent>>

    suspend fun getClientTargets(clientId: UserId): Result<ClientTargets>
}
