package dev.andre.nutritionist.domain.repository

import dev.andre.nutritionist.domain.model.MenuDraft
import dev.andre.nutritionist.domain.model.UserId

/** Составленное, но ещё не добавленное в дневник меню переживает закрытие окна и приложения. */
interface MenuDraftStore {
    /** null — черновика нет или он не читается. */
    suspend fun load(userId: UserId): MenuDraft?

    suspend fun save(userId: UserId, draft: MenuDraft)

    suspend fun clear(userId: UserId)
}
