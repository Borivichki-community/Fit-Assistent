package dev.andre.nutritionist.recipe.infrastructure.grpc.client

import com.budgetntr.proto.profile.v1.GetPublicProfilesRequest
import com.budgetntr.proto.profile.v1.ProfileServiceGrpcKt
import dev.andre.nutritionist.recipe.config.RecipeProperties
import io.grpc.ManagedChannel
import io.grpc.Metadata
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.stereotype.Component
import java.util.concurrent.TimeUnit

/** Разрешил ли автор копировать свои материалы. */
fun interface AuthorPrivacy {
    suspend fun allowsCopy(
        authorId: String,
        callerId: String,
    ): Boolean
}

/**
 * Читает видимость профиля из profile-service. Ошибка сети не превращается в разрешение:
 * вызов завершается ошибкой gRPC, и копирование не выполняется.
 */
@Component
class ProfileAuthorPrivacy(
    @Qualifier("profileChannel") channel: ManagedChannel,
    private val settings: RecipeProperties,
) : AuthorPrivacy {
    private val stub = ProfileServiceGrpcKt.ProfileServiceCoroutineStub(channel)

    override suspend fun allowsCopy(
        authorId: String,
        callerId: String,
    ): Boolean {
        val headers = Metadata().apply { put(CatalogClient.userHeader, callerId) }
        val response =
            stub
                .withDeadlineAfter(settings.profileDeadline.toMillis(), TimeUnit.MILLISECONDS)
                .getPublicProfiles(GetPublicProfilesRequest.newBuilder().addUserIds(authorId).build(), headers)
        return response.profilesList.firstOrNull { it.userId == authorId }?.isOpen ?: true
    }
}
