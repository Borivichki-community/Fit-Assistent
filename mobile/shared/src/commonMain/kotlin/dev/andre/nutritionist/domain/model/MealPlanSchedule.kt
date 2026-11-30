package dev.andre.nutritionist.domain.model

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/**
 * Какие дни плана ложатся на какие даты, если применить его с каждой из [starts]:
 * однодневный план повторяется в выбранные даты, многодневный идёт подряд от выбранной.
 * Дни без блюд пропускаются.
 */
fun MealPlanTemplate.scheduleFrom(starts: List<LocalDate>): List<Pair<LocalDate, MealPlanDay>> =
    starts.distinct().sorted().flatMap { start ->
        days.filter { it.items.isNotEmpty() }
            .sortedBy { it.dayNumber }
            .map { day -> start.plus(day.dayNumber - 1, DateTimeUnit.DAY) to day }
    }
