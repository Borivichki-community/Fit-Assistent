package dev.andre.nutritionist.presentation.formatters

import dev.andre.nutritionist.domain.model.CoachWork

object CoachWorkFormatter {
    /** «Казань · зал «Атлет» · выезд»; null — тренер этого не указал. */
    fun format(work: CoachWork): String? = listOfNotNull(
        work.city.takeIf { it.isNotBlank() },
        work.gym.takeIf { it.isNotBlank() }?.let { "зал «$it»" },
        "только планы".takeIf { work.plansOnly },
        "выезд".takeIf { work.homeVisits },
        "частный тренер".takeIf { work.privateTrainer },
    ).joinToString(" · ").ifEmpty { null }
}
