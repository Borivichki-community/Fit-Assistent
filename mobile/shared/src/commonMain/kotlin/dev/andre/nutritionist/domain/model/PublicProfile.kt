package dev.andre.nutritionist.domain.model

/** Публичная часть профиля автора. */
data class PublicProfile(
    val userId: UserId,
    val displayName: String,
    val isOpen: Boolean,
    val followersCount: Long = 0L,
    val followedByMe: Boolean = false,
    val avatarImageId: ImageId? = null,
    /** Видимость изменена без связи и ещё не отправлена на сервер. */
    val isPending: Boolean = false,
    /** Уникальное имя для поиска; null — не выбрано или неизвестно без связи. */
    val username: String? = null,
    /** Человек сам внёс себя в список тренеров. */
    val offersCoaching: Boolean = false,
    val coachingAbout: String = "",
)
