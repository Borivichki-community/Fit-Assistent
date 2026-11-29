package dev.andre.nutritionist.profile.domain.model

/** Публичная часть профиля автора, видимая другим пользователям. */
data class PublicProfile(
    val userId: UserId,
    val displayName: String,
    val isOpen: Boolean,
    val followersCount: Long,
    val followedByCaller: Boolean,
)
