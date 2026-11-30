package dev.andre.nutritionist.domain.settings

import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

private const val LAST_FESTIVE_JANUARY_DAY = 14

/** Новогоднее оформление показывается с 1 декабря по 14 января. */
fun LocalDate.isNewYearSeason(): Boolean =
    month == Month.DECEMBER || (month == Month.JANUARY && day <= LAST_FESTIVE_JANUARY_DAY)

/** Нужны ли сегодня гирлянда и снег: идёт сезон и пользователь их не выключил. */
fun AppSettings.showsFestiveDecor(
    today: LocalDate = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date,
): Boolean = festiveEffectsEnabled && today.isNewYearSeason()
