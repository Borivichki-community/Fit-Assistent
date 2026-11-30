package dev.andre.nutritionist.presentation.formatters

import dev.andre.nutritionist.domain.error.DomainError

/** Текст ошибки для экрана: сообщения библиотек и сервера пользователю ничего не говорят. */
object ErrorMessageFormatter {
    const val OFFLINE = "Нет связи с сервером. Повторите, когда появится сеть"

    /**
     * Собственные сообщения приложения написаны по-русски и показываются как есть;
     * вместо остальных берётся [fallback].
     */
    fun format(error: Throwable, fallback: String): String {
        if (error is DomainError.NetworkUnavailable) return OFFLINE
        return error.message?.trim()?.takeIf { it.startsInRussian() } ?: fallback
    }

    private fun String.startsInRussian(): Boolean =
        firstOrNull(Char::isLetter)?.let { it in 'А'..'я' || it == 'Ё' || it == 'ё' } == true
}
