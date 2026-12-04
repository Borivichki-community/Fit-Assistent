package dev.andre.nutritionist.domain.repository

import dev.andre.nutritionist.domain.model.UserId

/** Согласия пользователя и его чёрный список. */
interface SafetyRepository {
    /** Отмечено ли на сервере, что пользователь принял эту редакцию документов. */
    suspend fun isLegalAccepted(version: String): Result<Boolean>

    suspend fun acceptLegal(version: String): Result<Unit>

    /** Чёрный список, сохранённый на устройстве: по нему скрываются чужие карточки и без связи. */
    fun savedBlockedUsers(): Set<UserId>

    suspend fun loadBlockedUsers(): Result<Set<UserId>>

    suspend fun setUserBlocked(userId: UserId, blocked: Boolean): Result<Set<UserId>>
}
