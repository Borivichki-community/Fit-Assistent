package dev.andre.nutritionist.data.repository

import dev.andre.nutritionist.domain.model.CoachCover
import dev.andre.nutritionist.domain.model.CoachWork
import com.budgetntr.proto.profile.v1.SetCoachCoverRequest
import com.budgetntr.proto.profile.v1.GetPublicProfilesRequest
import com.budgetntr.proto.profile.v1.ListCoachesRequest
import com.budgetntr.proto.profile.v1.ListFollowingRequest
import com.budgetntr.proto.profile.v1.PublicProfileProto
import com.budgetntr.proto.profile.v1.SearchPeopleRequest
import com.budgetntr.proto.profile.v1.SetFollowRequest
import com.budgetntr.proto.profile.v1.UpdatePublicProfileRequest
import dev.andre.nutritionist.data.remote.grpc.SocialGrpcServiceClient
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.ImageId
import dev.andre.nutritionist.domain.model.PagedResult
import dev.andre.nutritionist.domain.model.PublicProfile
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.SocialRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.settings.AppSettingsRepository
import dev.andre.nutritionist.domain.settings.SavedVisibility
import dev.andre.nutritionist.domain.sync.SyncScheduler

class SocialRepositoryImpl(
    private val client: SocialGrpcServiceClient,
    private val dispatchers: CoroutineDispatchers,
    private val settings: AppSettingsRepository? = null,
    private val userIdProvider: UserIdProvider? = null,
    private val syncScheduler: SyncScheduler? = null,
) : SocialRepository {

    override suspend fun getPublicProfiles(userIds: List<UserId>): Result<List<PublicProfile>> = call {
        val ids = userIds.map { it.raw }.filter { it.isNotBlank() }.distinct()
        ids.chunked(MAX_BATCH).flatMap { batch ->
            client.getPublicProfiles(GetPublicProfilesRequest(batch)).profiles.map { it.toDomain() }
        }
    }

    override suspend fun searchPeople(query: String): Result<List<PublicProfile>> = call {
        client.searchPeople(SearchPeopleRequest(query.trim())).profiles.map { it.toDomain() }
    }

    override suspend fun listFollowing(pageToken: String?): Result<PagedResult<PublicProfile>> = call {
        val page = client.listFollowing(ListFollowingRequest(pageToken = pageToken.orEmpty()))
        PagedResult(page.profiles.map { it.toDomain() }, page.nextPageToken.ifBlank { null })
    }

    override suspend fun listCoaches(pageToken: String?, filter: CoachWork): Result<PagedResult<PublicProfile>> = call {
        val request = ListCoachesRequest(
            pageToken = pageToken.orEmpty(),
            city = filter.city,
            gym = filter.gym,
            plansOnly = filter.plansOnly,
            homeVisits = filter.homeVisits,
            privateTrainer = filter.privateTrainer,
        )
        val page = client.listCoaches(request)
        PagedResult(page.profiles.map { it.toDomain() }, page.nextPageToken.ifBlank { null })
    }

    override suspend fun updateMyCoachCard(
        offersCoaching: Boolean,
        about: String,
        work: CoachWork,
    ): Result<PublicProfile> = call {
        val request = UpdatePublicProfileRequest(
            offersCoaching = offersCoaching,
            coachingAbout = about,
            coachCity = work.city,
            coachGym = work.gym,
            plansOnly = work.plansOnly,
            homeVisits = work.homeVisits,
            privateTrainer = work.privateTrainer,
        )
        client.updatePublicProfile(request).toDomain()
    }

    override suspend fun setMyCoachCover(cover: CoachCover): Result<PublicProfile> = call {
        client.updatePublicProfile(UpdatePublicProfileRequest(coachCover = CoachCover.encode(cover))).toDomain()
    }

    override suspend fun uploadMyCoachCover(content: ByteArray): Result<PublicProfile> = call {
        client.setCoachCover(SetCoachCoverRequest(content)).toDomain()
    }

    /** Без связи отдаёт запомненную видимость, а её изменение ставит в очередь. */
    override suspend fun updateMyPublicProfile(displayName: String?, isOpen: Boolean?): Result<PublicProfile> {
        val saved = savedVisibility()
        val queued = saved?.takeIf { it.isPending }?.isOpen
        return call {
            client.updatePublicProfile(UpdatePublicProfileRequest(displayName, isOpen ?: queued)).toDomain()
        }.onSuccess { remember(it) }.recoverCatching { error ->
            if (saved == null) throw error
            val shown = if (isOpen == null) {
                saved
            } else {
                if (error !is DomainError.NetworkUnavailable) throw error
                saved.copy(isOpen = isOpen, isPending = true).also {
                    store(it)
                    syncScheduler?.scheduleDiarySync()
                }
            }
            PublicProfile(
                userId = shown.userId,
                displayName = displayName.orEmpty(),
                isOpen = shown.isOpen,
                followersCount = shown.followersCount,
                isPending = shown.isPending,
            )
        }
    }

    override suspend fun syncPendingVisibility(): Result<Unit> {
        val pending = savedVisibility()?.takeIf { it.isPending } ?: return Result.success(Unit)
        return call {
            client.updatePublicProfile(UpdatePublicProfileRequest(null, pending.isOpen)).toDomain()
        }.map { sent ->
            // Пока шла отправка, пользователь мог переключить видимость ещё раз.
            if (savedVisibility() == pending) remember(sent)
        }
    }

    /** Запомненное значение другого вошедшего пользователя не используется. */
    private fun savedVisibility(): SavedVisibility? =
        settings?.settings?.value?.profileVisibility?.takeIf { it.userId == userIdProvider?.getUserId() }

    private suspend fun remember(profile: PublicProfile) {
        if (profile.userId == userIdProvider?.getUserId()) {
            store(SavedVisibility(profile.userId, profile.isOpen, profile.followersCount))
        }
    }

    private suspend fun store(visibility: SavedVisibility) {
        settings?.update { it.copy(profileVisibility = visibility) }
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
        username = username.takeIf { it.isNotBlank() },
        offersCoaching = offersCoaching,
        coachingAbout = coachingAbout,
        work = CoachWork(coachCity, coachGym, plansOnly, homeVisits, privateTrainer),
        coachCover = CoachCover.decode(coachCover),
    )

    private companion object {
        const val MAX_BATCH = 100
    }
}
