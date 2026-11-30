package dev.andre.nutritionist.presentation.formatters

import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.isHiddenFromOthers

/** Сколько читателей отметили и скопировали опубликованную карточку; нули не показываются. */
object PopularityFormatter {

    fun labels(visibility: ContentVisibility, likes: Int, copies: Int): List<String> =
        if (visibility.isHiddenFromOthers) {
            emptyList()
        } else {
            listOfNotNull(
                "♥ $likes".takeIf { likes > 0 },
                "Копий: $copies".takeIf { copies > 0 },
            )
        }
}
