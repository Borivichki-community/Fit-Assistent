package dev.andre.nutritionist.domain.repository

import dev.andre.nutritionist.domain.model.PublicProfile
import dev.andre.nutritionist.domain.model.UserId

/** Видимость профиля и подписки на авторов. */
interface SocialRepository {
    suspend fun getPublicProfiles(userIds: List<UserId>): Result<List<PublicProfile>>

    /** Меняет только переданные поля профиля текущего пользователя. */
    suspend fun updateMyPublicProfile(
        displayName: String? = null,
        isOpen: Boolean? = null,
    ): Result<PublicProfile>

    suspend fun setFollow(authorId: UserId, follow: Boolean): Result<PublicProfile>

    /** Люди по началу имени пользователя или по почте целиком, без себя. */
    suspend fun searchPeople(query: String): Result<List<PublicProfile>> = Result.success(emptyList())

    suspend fun setUsername(username: String): Result<PublicProfile> =
        Result.failure(UnsupportedOperationException())

    /** Отправляет видимость профиля, изменённую без связи. */
    suspend fun syncPendingVisibility(): Result<Unit> = Result.success(Unit)
}
