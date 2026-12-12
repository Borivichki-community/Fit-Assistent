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
    val work: CoachWork = CoachWork(),
    /** Фон шапки карточки тренера. */
    val coachCover: CoachCover = CoachCover.Default,
)

/** Где и как работает тренер. В поиске тренеров пустое поле и снятый признак никого не отсеивают. */
data class CoachWork(
    val city: String = "",
    val gym: String = "",
    /** Только составляет планы, без очных занятий. */
    val plansOnly: Boolean = false,
    val homeVisits: Boolean = false,
    val privateTrainer: Boolean = false,
) {
    fun trimmed(): CoachWork = copy(city = city.trim(), gym = gym.trim())

    /** Обрезает названия до того, что примет сервер. */
    fun limited(): CoachWork = copy(city = city.take(MAX_CITY), gym = gym.take(MAX_GYM))

    private companion object {
        const val MAX_CITY = 80
        const val MAX_GYM = 120
    }
}
