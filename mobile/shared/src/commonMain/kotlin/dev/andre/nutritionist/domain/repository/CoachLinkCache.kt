package dev.andre.nutritionist.domain.repository

import dev.andre.nutritionist.domain.model.CoachStudentLink
import dev.andre.nutritionist.domain.model.UserId

/** Последний полученный список связей «тренер — клиент»: открывается без сети. */
interface CoachLinkCache {
    /** null — список этого пользователя ещё не получали. */
    suspend fun read(userId: UserId): List<CoachStudentLink>?

    suspend fun write(userId: UserId, links: List<CoachStudentLink>)
}
