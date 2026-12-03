package dev.andre.nutritionist.domain.repository

import dev.andre.nutritionist.domain.model.CardLink

enum class CardMarkKind {
    LIKE,
    COPY,
}

/** Отметки на чужих опубликованных карточках: «нравится» (избранное) и копирование себе. */
interface CardMarkRepository {
    /** Запоминает отметку и отправит её, когда будет связь; карточки без сервера пропускаются. */
    suspend fun mark(card: CardLink, kind: CardMarkKind, active: Boolean)

    suspend fun syncPending(): Result<Unit>
}
