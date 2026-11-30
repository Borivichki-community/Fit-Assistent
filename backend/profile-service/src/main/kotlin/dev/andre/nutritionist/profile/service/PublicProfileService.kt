package dev.andre.nutritionist.profile.service

import dev.andre.nutritionist.media.SanitizedImage
import dev.andre.nutritionist.profile.domain.model.PublicProfile
import dev.andre.nutritionist.profile.domain.model.UserId
import dev.andre.nutritionist.profile.persistence.entity.ProfileAvatarEntity
import dev.andre.nutritionist.profile.persistence.repository.AuthorFollowJpaRepository
import dev.andre.nutritionist.profile.persistence.repository.ProfileAvatarJpaRepository
import dev.andre.nutritionist.profile.persistence.repository.PublicProfileJpaRepository
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

class ClosedProfileException : RuntimeException("The author's profile is closed")

class UsernameTakenException : RuntimeException("Это имя пользователя уже занято")

@Service
class PublicProfileService(
    private val profiles: PublicProfileJpaRepository,
    private val follows: AuthorFollowJpaRepository,
    private val avatars: ProfileAvatarJpaRepository,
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
        val photos = avatars.findReferences(ids).associate { it.userId to it.imageId }
        return userIds.map { userId ->
            val profile = stored[userId.raw]
            PublicProfile(
                userId = userId,
                displayName = profile?.displayName.orEmpty(),
                isOpen = profile?.isOpen ?: true,
                followersCount = followers[userId.raw] ?: 0L,
                followedByCaller = userId.raw in followed,
                avatarImageId = photos[userId.raw],
                username = profile?.username,
            )
        }
    }

    @Transactional
    fun update(
        userId: UserId,
        displayName: String?,
        isOpen: Boolean?,
        username: String? = null,
        email: String? = null,
    ): PublicProfile {
        val cleanName = displayName?.trim()?.take(MAX_NAME_LENGTH)?.takeIf { it.isNotEmpty() }
        val chosen = username?.let(::cleanUsername)
        profiles.upsert(userId.raw, cleanName, isOpen)
        val address = email?.trim()?.lowercase()?.takeIf { it.length in 3..MAX_EMAIL_LENGTH && '@' in it }
        if (chosen != null || address != null) {
            try {
                profiles.updateContacts(userId.raw, chosen, address)
            } catch (_: DataIntegrityViolationException) {
                throw UsernameTakenException()
            }
        }
        return find(listOf(userId), userId).single()
    }

    /**
     * Почта ищется только целиком, чтобы адреса нельзя было перебрать по началу;
     * имя пользователя — по началу не короче трёх знаков. Себя пользователь не находит.
     */
    @Transactional(readOnly = true)
    fun search(
        query: String,
        caller: UserId,
    ): List<PublicProfile> {
        val text = query.trim().lowercase()
        val found =
            if (text.indexOf('@') > 0) {
                profiles.findTop10ByEmailAndUserIdNot(text, caller.raw)
            } else {
                val prefix = text.removePrefix("@")
                require(prefix.length >= MIN_USERNAME_LENGTH) {
                    "Введите не меньше $MIN_USERNAME_LENGTH знаков имени пользователя или почту целиком"
                }
                profiles.findTop10ByUsernameStartingWithAndUserIdNotOrderByUsername(prefix, caller.raw)
            }
        return find(found.map { UserId(it.userId) }, caller)
    }

    private fun cleanUsername(raw: String): String {
        val name = raw.trim().removePrefix("@").lowercase()
        require(USERNAME.matches(name)) {
            "Имя пользователя: от 3 до 30 латинских букв, цифр, «_» и «.», первой должна быть буква"
        }
        return name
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

    /** @param image null удаляет фото. */
    @Transactional
    fun setAvatar(
        userId: UserId,
        image: SanitizedImage?,
    ): PublicProfile {
        val stored = avatars.findById(userId.raw).orElse(null)
        when {
            image == null -> {
                stored?.let { avatars.delete(it) }
            }

            stored == null -> {
                avatars.save(ProfileAvatarEntity(userId = userId.raw, imageId = image.id, content = image.content))
            }

            stored.imageId != image.id -> {
                stored.imageId = image.id
                stored.content = image.content
                stored.updatedAt = Instant.now()
            }
        }
        avatars.flush()
        return find(listOf(userId), userId).single()
    }

    @Transactional(readOnly = true)
    fun getAvatar(imageId: UUID): ByteArray =
        avatars.findFirstByImageId(imageId)?.content ?: throw NoSuchElementException("Image $imageId not found")

    companion object {
        const val MAX_BATCH = 100
        const val MAX_USER_ID_LENGTH = 64
        const val MAX_NAME_LENGTH = 120
        const val MAX_EMAIL_LENGTH = 255
        const val MIN_USERNAME_LENGTH = 3
        private val USERNAME = Regex("[a-z][a-z0-9_.]{2,29}")
    }
}
