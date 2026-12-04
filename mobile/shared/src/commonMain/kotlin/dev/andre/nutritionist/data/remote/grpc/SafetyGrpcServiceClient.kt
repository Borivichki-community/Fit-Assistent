package dev.andre.nutritionist.data.remote.grpc

import com.budgetntr.proto.profile.v1.LegalRequest
import com.budgetntr.proto.profile.v1.LegalStatusResponse
import com.budgetntr.proto.recipe.v1.BlockedUsersResponse
import com.budgetntr.proto.recipe.v1.SetUserBlockedRequest

/** Согласия хранит ProfileService, чёрный список — RecipeAiService. */
interface SafetyGrpcServiceClient {
    suspend fun acceptLegal(request: LegalRequest): LegalStatusResponse

    suspend fun getLegalStatus(request: LegalRequest): LegalStatusResponse

    suspend fun setUserBlocked(request: SetUserBlockedRequest): BlockedUsersResponse

    suspend fun listBlockedUsers(): BlockedUsersResponse
}
