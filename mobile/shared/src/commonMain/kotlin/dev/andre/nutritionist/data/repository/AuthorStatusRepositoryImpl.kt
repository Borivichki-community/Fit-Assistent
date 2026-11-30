package dev.andre.nutritionist.data.repository

import com.budgetntr.proto.recipe.v1.AuthorStatusResponse
import com.budgetntr.proto.recipe.v1.GetAuthorStatusRequest
import com.budgetntr.proto.recipe.v1.RequestTrustedAuthorRequest
import dev.andre.nutritionist.data.remote.grpc.AuthorStatusGrpcServiceClient
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.AuthorStatus
import dev.andre.nutritionist.domain.model.TrustedRequestState
import dev.andre.nutritionist.domain.repository.AuthorStatusRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext

class AuthorStatusRepositoryImpl(
    private val client: AuthorStatusGrpcServiceClient,
    private val dispatchers: CoroutineDispatchers,
) : AuthorStatusRepository {

    override suspend fun status(): Result<AuthorStatus> = call {
        client.getAuthorStatus(GetAuthorStatusRequest())
    }

    override suspend fun requestTrusted(message: String): Result<AuthorStatus> = call {
        client.requestTrustedAuthor(RequestTrustedAuthorRequest(message.trim()))
    }

    private suspend fun call(block: suspend () -> AuthorStatusResponse): Result<AuthorStatus> =
        withContext(dispatchers.io) {
            runCatching { block().toDomain() }.onFailure { if (it is CancellationException) throw it }
        }

    private fun AuthorStatusResponse.toDomain() = AuthorStatus(
        publishedRecipes = publishedRecipes,
        publishedLimit = publishedLimit.takeIf { it > 0 },
        request = TrustedRequestState.entries.firstOrNull { it.name == requestState } ?: TrustedRequestState.NONE,
    )
}
