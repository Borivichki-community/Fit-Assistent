package dev.andre.nutritionist.data.remote.grpc

import com.budgetntr.proto.recipe.v1.ListCoachingEventsResponse
import com.budgetntr.proto.recipe.v1.AssignMealPlanRequest
import com.budgetntr.proto.recipe.v1.CancelMealPlanAssignmentRequest
import com.budgetntr.proto.recipe.v1.ClientTargetsDtoProto
import com.budgetntr.proto.recipe.v1.CoachLinkResponse
import com.budgetntr.proto.recipe.v1.EndCoachLinkRequest
import com.budgetntr.proto.recipe.v1.ListMealPlanAssignmentsResponse
import com.budgetntr.proto.recipe.v1.ListMyEntitlementsResponse
import com.budgetntr.proto.recipe.v1.PlanAssignmentResponse
import com.budgetntr.proto.recipe.v1.RequestCoachRequest
import com.budgetntr.proto.recipe.v1.RespondMealPlanAssignmentRequest
import com.budgetntr.proto.recipe.v1.SetClientTargetsRequest
import com.budgetntr.proto.recipe.v1.UpdateCoachLinkProgressRequest
import com.budgetntr.proto.recipe.v1.UpdateCoachLinkRequest

/** Тренерские методы recipe-ai-service и нормы клиента из profile-service. */
interface CoachingGrpcServiceClient {
    suspend fun requestCoach(request: RequestCoachRequest): CoachLinkResponse

    suspend fun updateCoachLink(request: UpdateCoachLinkRequest): CoachLinkResponse

    suspend fun endCoachLink(request: EndCoachLinkRequest): CoachLinkResponse

    suspend fun assignMealPlan(request: AssignMealPlanRequest): PlanAssignmentResponse

    suspend fun respondMealPlanAssignment(request: RespondMealPlanAssignmentRequest): PlanAssignmentResponse

    suspend fun cancelMealPlanAssignment(request: CancelMealPlanAssignmentRequest): PlanAssignmentResponse

    suspend fun listMealPlanAssignments(): ListMealPlanAssignmentsResponse

    suspend fun listMyEntitlements(): ListMyEntitlementsResponse

    suspend fun listCoachingEvents(): ListCoachingEventsResponse

    suspend fun getClientTargets(clientId: String): ClientTargetsDtoProto

    suspend fun updateCoachLinkProgress(request: UpdateCoachLinkProgressRequest): CoachLinkResponse =
        throw UnsupportedOperationException("Progress access is not supported by this client")

    suspend fun setClientTargets(request: SetClientTargetsRequest): ClientTargetsDtoProto =
        throw UnsupportedOperationException("Setting targets is not supported by this client")
}
