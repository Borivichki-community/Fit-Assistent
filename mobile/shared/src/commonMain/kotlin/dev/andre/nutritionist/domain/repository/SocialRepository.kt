package dev.andre.nutritionist.domain.repository

import dev.andre.nutritionist.domain.model.CoachCover
import dev.andre.nutritionist.domain.model.CoachWork
import dev.andre.nutritionist.domain.model.PagedResult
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

    /** Авторы, на которых подписан пользователь, новые подписки первыми, порциями. */
    suspend fun listFollowing(pageToken: String? = null): Result<PagedResult<PublicProfile>> =
        Result.success(PagedResult(emptyList()))

    /** Открытые профили тренеров по имени, порциями. */
    suspend fun listCoaches(
        pageToken: String? = null,
        filter: CoachWork = CoachWork(),
    ): Result<PagedResult<PublicProfile>> =
        Result.success(PagedResult(emptyList()))

    /** Анкета тренера текущего пользователя; нужна связь. */
    suspend fun updateMyCoachCard(offersCoaching: Boolean, about: String, work: CoachWork): Result<PublicProfile>

    /** Готовый фон шапки тренера или уже загруженная своя картинка; нужна связь. */
    suspend fun setMyCoachCover(cover: CoachCover): Result<PublicProfile> =
        Result.failure(UnsupportedOperationException("Coach cover is not supported"))

    /** Загружает свою картинку и делает её фоном шапки; нужна связь. */
    suspend fun uploadMyCoachCover(content: ByteArray): Result<PublicProfile> =
        Result.failure(UnsupportedOperationException("Coach cover is not supported"))

    /** Отправляет видимость профиля, изменённую без связи. */
    suspend fun syncPendingVisibility(): Result<Unit> = Result.success(Unit)
}
