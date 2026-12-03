package dev.andre.nutritionist.presentation.formatters

import dev.andre.nutritionist.domain.model.UserId

/** Имя автора; пока пользователь не сообщил имя, показывается короткий идентификатор. */
object AuthorNameFormatter {
    fun format(userId: UserId, displayName: String?): String =
        displayName?.trim()?.takeIf { it.isNotEmpty() } ?: "Автор ${userId.raw.take(ID_PREVIEW)}"

    private const val ID_PREVIEW = 8
}
