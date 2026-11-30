package dev.andre.nutritionist.data.remote.grpc

import com.budgetntr.proto.recipe.v1.AuthorStatusResponse
import com.budgetntr.proto.recipe.v1.GetAuthorStatusRequest
import com.budgetntr.proto.recipe.v1.RequestTrustedAuthorRequest

interface AuthorStatusGrpcServiceClient {
    suspend fun getAuthorStatus(request: GetAuthorStatusRequest): AuthorStatusResponse

    suspend fun requestTrustedAuthor(request: RequestTrustedAuthorRequest): AuthorStatusResponse
}
