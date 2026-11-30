package dev.andre.nutritionist.data.remote.grpc

import com.budgetntr.proto.recipe.v1.ListProgressRequest
import com.budgetntr.proto.recipe.v1.ListProgressResponse
import com.budgetntr.proto.recipe.v1.SaveProgressEntryRequest

/** Замеры в сервисе рецептов и коучинга. */
interface ProgressGrpcServiceClient {
    suspend fun save(request: SaveProgressEntryRequest)

    suspend fun list(request: ListProgressRequest): ListProgressResponse
}
