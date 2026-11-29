package dev.andre.nutritionist.profile.service

import dev.andre.nutritionist.profile.domain.model.PublicProfile
import dev.andre.nutritionist.profile.domain.model.UserId
import dev.andre.nutritionist.profile.persistence.repository.AuthorFollowJpaRepository
import dev.andre.nutritionist.profile.persistence.repository.PublicProfileJpaRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

class ClosedProfileException : RuntimeException("The author's profile is closed")

@Service
class PublicProfileService(
    private val profiles: PublicProfileJpaRepository,
    private val follows: AuthorFollowJpaRepository,
) {
    /** Пользователь без записи считается открытым и безымянным. */
    @Transactional(readOnly = true)
    fun find(
        userIds: List<UserId>,
        caller: UserId,
    ): List<PublicProfile> {
        if (userIds.isEmpty()) return emptyList()
        val ids = userIds.map { it.raw }
        val stored = profiles.findAllById(ids).associateBy { it.userId }
        val followers = follows.countFollowers(ids).associate { it.authorId to it.followers }
        val followed = follows.followedAuthors(caller.raw, ids).toSet()
        return userIds.map { userId ->
            val profile = stored[userId.raw]
            PublicProfile(
                userId = userId,
                displayName = profile?.displayName.orEmpty(),
                isOpen = profile?.isOpen ?: true,
                followersCount = followers[userId.raw] ?: 0L,
                followedByCaller = userId.raw in followed,
            )
        }
    }

    @Transactional
    fun update(
        userId: UserId,
        displayName: String?,
        isOpen: Boolean?,
    ): PublicProfile {
        val cleanName = displayName?.trim()?.take(MAX_NAME_LENGTH)?.takeIf { it.isNotEmpty() }
        profiles.upsert(userId.raw, cleanName, isOpen)
        return find(listOf(userId), userId).single()
    }

    /** Отписаться можно всегда, подписаться — только на открытый профиль. */
    @Transactional
    fun setFollow(
        follower: UserId,
        author: UserId,
        follow: Boolean,
    ): PublicProfile {
        if (follow) {
            if (profiles.findById(author.raw).map { !it.isOpen }.orElse(false)) throw ClosedProfileException()
            follows.follow(follower.raw, author.raw)
        } else {
            follows.unfollow(follower.raw, author.raw)
        }
        return find(listOf(author), follower).single()
    }

    companion object {
        const val MAX_BATCH = 100
        const val MAX_USER_ID_LENGTH = 64
        const val MAX_NAME_LENGTH = 120
    }
}
