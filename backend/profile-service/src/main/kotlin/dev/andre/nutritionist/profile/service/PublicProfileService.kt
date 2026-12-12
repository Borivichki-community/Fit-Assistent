package dev.andre.nutritionist.profile.service

import dev.andre.nutritionist.media.SanitizedImage
import dev.andre.nutritionist.profile.domain.model.CoachCover
import dev.andre.nutritionist.profile.domain.model.CoachWork
import dev.andre.nutritionist.profile.domain.model.CoachWorkChange
import dev.andre.nutritionist.profile.domain.model.PublicProfile
import dev.andre.nutritionist.profile.domain.model.UserId
import dev.andre.nutritionist.profile.persistence.entity.ProfileAvatarEntity
import dev.andre.nutritionist.profile.persistence.entity.ProfileCoachCoverEntity
import dev.andre.nutritionist.profile.persistence.repository.AuthorFollowJpaRepository
import dev.andre.nutritionist.profile.persistence.repository.ProfileAvatarJpaRepository
import dev.andre.nutritionist.profile.persistence.repository.ProfileCoachCoverJpaRepository
import dev.andre.nutritionist.profile.persistence.repository.PublicProfileJpaRepository
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.Base64
import java.util.UUID

class ClosedProfileException : RuntimeException("The author's profile is closed")

/** @param nextPageToken пуст на последней странице. */
data class CoachPage(
    val coaches: List<PublicProfile>,
    val nextPageToken: String,
)

@Service
class PublicProfileService(
    private val profiles: PublicProfileJpaRepository,
    private val follows: AuthorFollowJpaRepository,
    private val avatars: ProfileAvatarJpaRepository,
    private val covers: ProfileCoachCoverJpaRepository,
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
                offersCoaching = profile?.offersCoaching ?: false,
                coachingAbout = profile?.coachingAbout.orEmpty(),
                work =
                    profile?.let {
                        CoachWork(it.coachCity, it.coachGym, it.plansOnly, it.homeVisits, it.privateTrainer)
                    } ?: CoachWork(),
                coachCover = profile?.coachCover.orEmpty(),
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
        offersCoaching: Boolean? = null,
        coachingAbout: String? = null,
        work: CoachWorkChange = CoachWorkChange(),
        coachCover: String? = null,
    ): PublicProfile {
        val cover = coachCover?.let { cleanCover(userId, it) }
        val cleanName = displayName?.trim()?.take(MAX_NAME_LENGTH)?.takeIf { it.isNotEmpty() }
        val login = username?.let(::loginName)
        profiles.upsert(userId.raw, cleanName, isOpen)
        if (offersCoaching != null || coachingAbout != null || work != CoachWorkChange()) {
            profiles.updateCoachCard(
                userId.raw,
                offersCoaching,
                coachingAbout?.trim()?.take(MAX_ABOUT_LENGTH),
                work.city?.trim()?.take(MAX_CITY_LENGTH),
                work.gym?.trim()?.take(MAX_GYM_LENGTH),
                work.plansOnly,
                work.homeVisits,
                work.privateTrainer,
            )
        }
        cover?.let { profiles.updateCoachCover(userId.raw, it) }
        val address = email?.trim()?.lowercase()?.takeIf { it.length in 3..MAX_EMAIL_LENGTH && '@' in it }
        if (login != null || address != null) {
            // Keycloak держит имена уникальными: прежний обладатель этого имени его уже сменил или удалён.
            if (login != null) profiles.releaseUsername(login, userId.raw)
            profiles.updateContacts(userId.raw, login, address)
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

    /** Открытые профили тех, кто сам внёс себя в список тренеров, по имени и без себя. */
    @Transactional(readOnly = true)
    fun coaches(
        caller: UserId,
        pageSize: Int,
        pageToken: String,
        filter: CoachWork = CoachWork(),
    ): CoachPage {
        val size = if (pageSize <= 0) DEFAULT_PAGE else pageSize.coerceAtMost(MAX_PAGE)
        val (afterId, afterName) = position(pageToken)
        val found =
            profiles.findCoaches(
                caller.raw,
                afterName,
                afterId,
                size + 1,
                filter.city
                    .trim()
                    .lowercase()
                    .take(MAX_CITY_LENGTH),
                filter.gym
                    .trim()
                    .lowercase()
                    .take(MAX_GYM_LENGTH),
                filter.plansOnly,
                filter.homeVisits,
                filter.privateTrainer,
            )
        val page = found.take(size)
        val last = page.lastOrNull().takeIf { found.size > size }
        val next = last?.let { encoder.encodeToString("${it.userId}\n${it.displayName}".toByteArray()) }
        return CoachPage(find(page.map { UserId(it.userId) }, caller), next.orEmpty())
    }

    /** Идентификатор и имя последнего показанного тренера. */
    private fun position(pageToken: String): Pair<String, String> {
        if (pageToken.isBlank()) return "" to ""
        val text = String(Base64.getUrlDecoder().decode(pageToken))
        require('\n' in text) { "Invalid page_token" }
        return text.substringBefore('\n') to text.substringAfter('\n')
    }

    /** Имя, равное адресу (вход через Google), не хранится: профиль виден другим людям. */
    private fun loginName(raw: String): String? = raw.trim().lowercase().takeIf(USERNAME::matches)

    /** Авторы, на которых подписан [caller], новые подписки первыми. Метка страницы — число уже показанных. */
    @Transactional(readOnly = true)
    fun following(
        caller: UserId,
        pageSize: Int,
        pageToken: String,
    ): CoachPage {
        val size = if (pageSize <= 0) DEFAULT_PAGE else pageSize.coerceAtMost(MAX_PAGE)
        val shown = if (pageToken.isBlank()) 0 else pageToken.toIntOrNull()
        require(shown != null && shown >= 0 && shown % size == 0) { "Invalid page_token" }
        // Лишняя запись показывает, есть ли следующая страница.
        val found = follows.following(caller.raw, PageRequest.of(shown / size, size))
        val hasMore = found.size == size && follows.following(caller.raw, PageRequest.of(shown + size, 1)).isNotEmpty()
        return CoachPage(find(found.map(::UserId), caller), if (hasMore) (shown + size).toString() else "")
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

    /** Фото профиля или своя картинка шапки тренера: обе видны всем, кому виден профиль. */
    @Transactional(readOnly = true)
    fun getAvatar(imageId: UUID): ByteArray =
        avatars.findFirstByImageId(imageId)?.content
            ?: covers.findFirstByImageId(imageId)?.content
            ?: throw NoSuchElementException("Image $imageId not found")

    /** Сохраняет свою картинку шапки и сразу делает её фоном; повтор той же картинки ничего не меняет. */
    @Transactional
    fun setCoachCoverImage(
        userId: UserId,
        image: SanitizedImage,
    ): PublicProfile {
        profiles.upsert(userId.raw, null, null)
        val stored = covers.findById(userId.raw).orElse(null)
        when {
            stored == null -> {
                covers.save(ProfileCoachCoverEntity(userId = userId.raw, imageId = image.id, content = image.content))
            }

            stored.imageId != image.id -> {
                stored.imageId = image.id
                stored.content = image.content
                stored.updatedAt = Instant.now()
            }
        }
        covers.flush()
        profiles.updateCoachCover(userId.raw, CoachCover.IMAGE_PREFIX + image.id)
        return find(listOf(userId), userId).single()
    }

    /** Пусто, известный градиент или своя уже загруженная картинка; иное — ошибка запроса. */
    private fun cleanCover(
        userId: UserId,
        raw: String,
    ): String {
        val cover = raw.trim()
        val isKnown =
            when {
                cover.isEmpty() -> {
                    true
                }

                cover.startsWith(CoachCover.GRADIENT_PREFIX) -> {
                    cover.removePrefix(CoachCover.GRADIENT_PREFIX) in CoachCover.GRADIENTS
                }

                cover.startsWith(CoachCover.IMAGE_PREFIX) -> {
                    covers.findById(userId.raw).map { it.imageId.toString() }.orElse(null) ==
                        cover.removePrefix(CoachCover.IMAGE_PREFIX)
                }

                else -> {
                    false
                }
            }
        require(isKnown) { "Unknown coach_cover" }
        return cover
    }

    companion object {
        const val MAX_BATCH = 100
        const val MAX_USER_ID_LENGTH = 64
        const val MAX_NAME_LENGTH = 120
        const val MAX_EMAIL_LENGTH = 255
        const val MIN_USERNAME_LENGTH = 3
        const val MAX_ABOUT_LENGTH = 1000
        const val MAX_CITY_LENGTH = 80
        const val MAX_GYM_LENGTH = 120
        private const val DEFAULT_PAGE = 20
        private const val MAX_PAGE = 50
        private val encoder = Base64.getUrlEncoder().withoutPadding()
        private val USERNAME = Regex("[\\p{L}\\p{N}_.-]{3,30}")
    }
}
