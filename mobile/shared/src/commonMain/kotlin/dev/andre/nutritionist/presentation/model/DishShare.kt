package dev.andre.nutritionist.presentation.model

import dev.andre.nutritionist.domain.model.CardLink

/** Карточка блюда, готовая к отправке: ссылкой, читаемым текстом или в JSON. */
data class DishShare(
    val subject: String,
    val text: String,
    val json: String,
    /** null — карточки ещё нет на сервере, дать на неё ссылку нельзя. */
    val link: CardLink? = null,
    /** Другой человек не откроет ссылку, пока карточка не опубликована. */
    val isLinkPrivate: Boolean = false,
)

/** Профиль или план, которыми делятся только ссылкой. */
data class LinkShare(
    val subject: String,
    val link: CardLink,
    val isLinkPrivate: Boolean = false,
)
