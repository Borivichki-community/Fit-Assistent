package dev.andre.nutritionist.presentation.model

import dev.andre.nutritionist.domain.model.PublicProfile
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.formatters.AuthorNameFormatter

/** Найденный человек, которого можно пригласить. */
data class PersonUiModel(val userId: UserId, val title: String, val subtitle: String)

fun PublicProfile.toPersonUiModel(): PersonUiModel = PersonUiModel(
    userId = userId,
    title = AuthorNameFormatter.format(userId, displayName),
    subtitle = username?.let { "@$it" } ?: "Найден по почте",
)
