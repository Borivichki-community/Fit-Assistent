package dev.andre.nutritionist.data.repository

import com.budgetntr.proto.profile.v1.GetPublicProfilesRequest
import com.budgetntr.proto.profile.v1.PublicProfileProto
import com.budgetntr.proto.profile.v1.SetFollowRequest
import com.budgetntr.proto.profile.v1.UpdatePublicProfileRequest
import dev.andre.nutritionist.data.remote.grpc.SocialGrpcServiceClient
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.ImageId
import dev.andre.nutritionist.domain.model.PublicProfile
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.SocialRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext

class SocialRepositoryImpl(
    private val client: SocialGrpcServiceClient,
    private val dispatchers: CoroutineDispatchers,
) : SocialRepository {

    override suspend fun getPublicProfiles(userIds: List<UserId>): Result<List<PublicProfile>> = call {
        val ids = userIds.map { it.raw }.filter { it.isNotBlank() }.distinct()
        ids.chunked(MAX_BATCH).flatMap { batch ->
            client.getPublicProfiles(GetPublicProfilesRequest(batch)).profiles.map { it.toDomain() }
        }
    }

    override suspend fun updateMyPublicProfile(displayName: String?, isOpen: Boolean?): Result<PublicProfile> = call {
        client.updatePublicProfile(UpdatePublicProfileRequest(displayName, isOpen)).toDomain()
    }

    override suspend fun setFollow(authorId: UserId, follow: Boolean): Result<PublicProfile> = call {
        client.setFollow(SetFollowRequest(authorId.raw, follow)).toDomain()
    }

    private suspend fun <T> call(block: suspend () -> T): Result<T> = withContext(dispatchers.io) {
        runCatching { block() }.onFailure { if (it is CancellationException) throw it }
    }

    private fun PublicProfileProto.toDomain(): PublicProfile = PublicProfile(
        userId = UserId(userId),
        displayName = displayName,
        isOpen = isOpen,
        followersCount = followersCount,
        followedByMe = followedByCaller,
        avatarImageId = avatarImageId.takeIf { it.isNotBlank() }?.let(::ImageId),
    )

    private companion object {
        const val MAX_BATCH = 100
    }
}
