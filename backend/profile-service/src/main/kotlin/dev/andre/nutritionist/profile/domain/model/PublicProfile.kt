package dev.andre.nutritionist.profile.domain.model

import java.util.UUID

/** Публичная часть профиля автора, видимая другим пользователям. */
data class PublicProfile(
    val userId: UserId,
    val displayName: String,
    val isOpen: Boolean,
    val followersCount: Long,
    val followedByCaller: Boolean,
    val avatarImageId: UUID? = null,
    val username: String? = null,
    val offersCoaching: Boolean = false,
    val coachingAbout: String = "",
    val work: CoachWork = CoachWork(),
    /** Фон шапки карточки тренера: пусто, "gradient:<ключ>" или "image:<uuid>". */
    val coachCover: String = "",
)

/** Где и как работает тренер; в поиске тренеров пустое значение не отбирает. */
data class CoachWork(
    val city: String = "",
    val gym: String = "",
    val plansOnly: Boolean = false,
    val homeVisits: Boolean = false,
    val privateTrainer: Boolean = false,
)

/** Изменение анкеты тренера; отсутствующее значение остаётся прежним. */
data class CoachWorkChange(
    val city: String? = null,
    val gym: String? = null,
    val plansOnly: Boolean? = null,
    val homeVisits: Boolean? = null,
    val privateTrainer: Boolean? = null,
)

/** Фон шапки карточки тренера. */
object CoachCover {
    const val GRADIENT_PREFIX = "gradient:"
    const val IMAGE_PREFIX = "image:"

    /** Готовые градиенты: телефон рисует их сам, сервер хранит только ключ. */
    val GRADIENTS = setOf("emerald", "sunset", "ocean", "berry", "forest")
}
