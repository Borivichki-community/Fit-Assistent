package dev.andre.nutritionist.domain.model

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/**
 * Сколько дат нужно, чтобы разложить план: по числу дней с блюдами. Пока блюда неизвестны,
 * берётся длительность плана.
 */
val MealPlanTemplate.datesNeeded: Int
    get() = days.count { it.items.isNotEmpty() }.takeIf { it > 0 } ?: durationDays.coerceAtLeast(1)

/** План на несколько дней: даты для него выбирают в календаре. */
val MealPlanTemplate.isMultiDay: Boolean
    get() = durationDays > 1 || datesNeeded > 1

/** Блюда есть только в одном дне: его можно повторить на любое число дат. */
val MealPlanTemplate.isRepeatable: Boolean
    get() = datesNeeded <= 1

/**
 * Дни с блюдами по порядку номеров ложатся на выбранные даты по порядку; единственный такой день
 * повторяется на каждой дате.
 */
fun MealPlanTemplate.scheduleOn(dates: List<LocalDate>): List<Pair<LocalDate, MealPlanDay>> {
    val filled = days.filter { it.items.isNotEmpty() }.sortedBy { it.dayNumber }
    val chosen = dates.distinct().sorted()
    return if (filled.size == 1) chosen.map { it to filled.first() } else chosen.zip(filled)
}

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
