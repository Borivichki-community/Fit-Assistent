package dev.andre.nutritionist.domain.settings

import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

/** Новогоднее оформление показывается всю зиму: с 1 декабря по последний день февраля (28 или 29). */
fun LocalDate.isNewYearSeason(): Boolean =
    month == Month.DECEMBER || month == Month.JANUARY || month == Month.FEBRUARY

/** Сколько дней осталось до 1 января; 0 — праздник уже наступил. */
fun daysUntilNewYear(
    today: LocalDate = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date,
): Int = if (today.month == Month.DECEMBER) {
    today.daysUntil(LocalDate(today.year + 1, Month.JANUARY, 1))
} else {
    0
}

/** Нужны ли сегодня гирлянда и снег: идёт сезон и пользователь их не выключил. */
fun AppSettings.showsFestiveDecor(
    today: LocalDate = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date,
): Boolean = festiveEffectsEnabled && today.isNewYearSeason()
