package dev.andre.nutritionist.data.local

import dev.andre.nutritionist.domain.repository.CardMarkKind

/** Вид карточки в неотправленной отметке. */
enum class MarkedCardType {
    PRODUCT,
    RECIPE,
    MEAL_PLAN,
}

data class PendingCardMark(
    val type: MarkedCardType,
    val cardId: String,
    val kind: CardMarkKind,
    val active: Boolean,
)

/** Неотправленные отметки: по одной на карточку и вид, новая заменяет прежнюю. */
interface CardMarkOutbox {
    fun save(mark: PendingCardMark)

    fun list(): List<PendingCardMark>

    /** Убирает отметку, только если за время отправки она не изменилась. */
    fun remove(mark: PendingCardMark)
}
