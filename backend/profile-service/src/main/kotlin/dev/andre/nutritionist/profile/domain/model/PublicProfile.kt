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
)
