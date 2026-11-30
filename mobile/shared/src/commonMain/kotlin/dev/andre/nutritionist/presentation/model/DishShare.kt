package dev.andre.nutritionist.presentation.model

/** Карточка блюда, готовая к отправке: читаемым текстом или в JSON. */
data class DishShare(
    val subject: String,
    val text: String,
    val json: String,
)
