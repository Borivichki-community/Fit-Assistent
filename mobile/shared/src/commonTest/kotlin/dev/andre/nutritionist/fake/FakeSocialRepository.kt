package dev.andre.nutritionist.fake

import dev.andre.nutritionist.domain.model.CoachWork
import dev.andre.nutritionist.domain.model.PagedResult
import dev.andre.nutritionist.domain.model.PublicProfile
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.SocialRepository

class FakeSocialRepository(
    private val currentUserId: UserId = UserId("me"),
) : SocialRepository {
    val profiles = mutableMapOf<UserId, PublicProfile>()
    var errorToThrow: Throwable? = null
    val updatedNames = mutableListOf<String?>()

    override suspend fun getPublicProfiles(userIds: List<UserId>): Result<List<PublicProfile>> {
        errorToThrow?.let { return Result.failure(it) }
        return Result.success(userIds.map { profileOf(it) })
    }

    override suspend fun updateMyPublicProfile(displayName: String?, isOpen: Boolean?): Result<PublicProfile> {
        errorToThrow?.let { return Result.failure(it) }
        updatedNames.add(displayName)
        val current = profileOf(currentUserId)
        val updated = current.copy(
            displayName = displayName ?: current.displayName,
            isOpen = isOpen ?: current.isOpen,
        )
        profiles[currentUserId] = updated
        return Result.success(updated)
    }

    var coachPages: Map<String?, PagedResult<PublicProfile>> = emptyMap()

    var askedFilters: List<CoachWork> = emptyList()

    override suspend fun listCoaches(pageToken: String?, filter: CoachWork): Result<PagedResult<PublicProfile>> {
        askedFilters = askedFilters + filter
        errorToThrow?.let { return Result.failure(it) }
        return Result.success(coachPages[pageToken] ?: PagedResult(emptyList()))
    }

    override suspend fun updateMyCoachCard(
        offersCoaching: Boolean,
        about: String,
        work: CoachWork,
    ): Result<PublicProfile> {
        errorToThrow?.let { return Result.failure(it) }
        val updated = profileOf(currentUserId).copy(offersCoaching = offersCoaching, coachingAbout = about, work = work)
        profiles[currentUserId] = updated
        return Result.success(updated)
    }

    var people: List<PublicProfile> = emptyList()

    override suspend fun searchPeople(query: String): Result<List<PublicProfile>> {
        errorToThrow?.let { return Result.failure(it) }
        return Result.success(people)
    }

    override suspend fun setFollow(authorId: UserId, follow: Boolean): Result<PublicProfile> {
        errorToThrow?.let { return Result.failure(it) }
        val current = profileOf(authorId)
        val updated = current.copy(
            followedByMe = follow,
            followersCount = current.followersCount + if (follow) 1 else -1,
        )
        profiles[authorId] = updated
        return Result.success(updated)
    }

    private fun profileOf(userId: UserId): PublicProfile =
        profiles[userId] ?: PublicProfile(userId, displayName = "", isOpen = true)
}
