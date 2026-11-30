package dev.andre.nutritionist.domain.model

import kotlinx.datetime.LocalDate

/** Что тренер сказал о дне клиента: последнее замечание и одобрен ли день. */
data class CoachDayNote(
    val date: LocalDate,
    val comment: String = "",
    val approved: Boolean = false,
)
