package dev.andre.nutritionist.presentation.formatters

import dev.andre.nutritionist.presentation.model.CalendarMonthDayUiModel
import dev.andre.nutritionist.presentation.model.DayOfWeekUiModel
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * Чистый KMP-форматтер дат, недель и времени на базе kotlinx-datetime.
 */
object DateFormatter {

    fun formatDayHeader(
        epochMs: Long,
        nowEpochMs: Long = Clock.System.now().toEpochMilliseconds(),
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): String {
        val targetDate = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(timeZone).date
        val todayDate = Instant.fromEpochMilliseconds(nowEpochMs).toLocalDateTime(timeZone).date
        val yesterdayDate = todayDate.minus(1, DateTimeUnit.DAY)

        return when (targetDate) {
            todayDate -> "Сегодня, ${targetDate.day} ${monthGenitive(targetDate.month)}"
            yesterdayDate -> "Вчера"
            else -> "${shortDayOfWeek(targetDate.dayOfWeek)}, ${targetDate.day} ${monthGenitive(targetDate.month)}"
        }
    }

    /** «Пн, 30 ноября». */
    fun formatDate(date: LocalDate): String =
        "${shortDayOfWeek(date.dayOfWeek)}, ${date.day} ${monthGenitive(date.month)}"

    /** Короткая подпись дня для выбора дат: «Пн 30». */
    fun formatDayChip(date: LocalDate): String = "${shortDayOfWeek(date.dayOfWeek)} ${date.day}"

    fun formatTime(
        epochMs: Long,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): String {
        val dateTime = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(timeZone)
        val hour = dateTime.hour.toString().padStart(2, '0')
        val minute = dateTime.minute.toString().padStart(2, '0')
        return "$hour:$minute"
    }

    /**
     * Полдень того календарного дня, на который указывает [dateEpochMs]. Прибавлять 12 часов к «началу дня» нельзя:
     * выбранный день хранится с временем суток, и вечерний момент уходил на следующий день.
     */
    fun noonOfDay(dateEpochMs: Long, timeZone: TimeZone): Instant {
        val date = Instant.fromEpochMilliseconds(dateEpochMs).toLocalDateTime(timeZone).date
        return LocalDateTime(date.year, date.month, date.day, 12, 0).toInstant(timeZone)
    }

    fun dayRangeEpochMs(
        epochMs: Long,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): Pair<Long, Long> {
        val date: LocalDate = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(timeZone).date
        val start = date.atStartOfDayIn(timeZone).toEpochMilliseconds()
        val endExclusive = date.plus(1, DateTimeUnit.DAY).atStartOfDayIn(timeZone).toEpochMilliseconds()
        return start to (endExclusive - 1L)
    }

    fun utcPickerDayToLocalStart(
        epochMs: Long,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): Long = Instant.fromEpochMilliseconds(epochMs)
        .toLocalDateTime(TimeZone.UTC).date.atStartOfDayIn(timeZone).toEpochMilliseconds()

    fun weekRangeEpochMs(
        epochMs: Long,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): Pair<Long, Long> {
        val selectedDate = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(timeZone).date
        val monday = selectedDate.minus(dayOffsetFromMonday(selectedDate.dayOfWeek), DateTimeUnit.DAY)
        val nextMonday = monday.plus(7, DateTimeUnit.DAY)
        val start = monday.atStartOfDayIn(timeZone).toEpochMilliseconds()
        val endExclusive = nextMonday.atStartOfDayIn(timeZone).toEpochMilliseconds()
        return start to (endExclusive - 1L)
    }

    fun weekDaysForDate(
        selectedDateEpochMs: Long,
        nowEpochMs: Long = Clock.System.now().toEpochMilliseconds(),
        datesWithMeals: Set<LocalDate> = emptySet(),
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): List<DayOfWeekUiModel> {
        val selectedDate = Instant.fromEpochMilliseconds(selectedDateEpochMs).toLocalDateTime(timeZone).date
        val todayDate = Instant.fromEpochMilliseconds(nowEpochMs).toLocalDateTime(timeZone).date
        val monday = selectedDate.minus(dayOffsetFromMonday(selectedDate.dayOfWeek), DateTimeUnit.DAY)

        return (0..6).map { offset ->
            val dayDate = monday.plus(offset, DateTimeUnit.DAY)
            val noonEpochMs = LocalDateTime(dayDate, LocalTime(12, 0)).toInstant(timeZone).toEpochMilliseconds()
            DayOfWeekUiModel(
                date = dayDate,
                dateEpochMs = noonEpochMs,
                dayOfWeekName = shortDayOfWeek(dayDate.dayOfWeek),
                dayOfMonth = dayDate.day.toString().padStart(2, '0'),
                isSelected = dayDate == selectedDate,
                isToday = dayDate == todayDate,
                hasLoggedMeals = datesWithMeals.contains(dayDate),
            )
        }
    }

    fun formatDateLabel(
        epochMs: Long,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): String {
        val date = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(timeZone).date
        return "${date.day} ${monthGenitive(date.month)} ${date.year}"
    }

    fun formatMonthYear(
        epochMs: Long,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): String {
        val date = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(timeZone).date
        return "${monthNominative(date.month)} ${date.year}"
    }

    fun formatMonthWeekLabel(
        epochMs: Long,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): String {
        val date = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(timeZone).date
        val firstOfMonth = LocalDate(date.year, date.month, 1)
        val weekNumber = (date.day - 1 + dayOffsetFromMonday(firstOfMonth.dayOfWeek)) / 7 + 1
        return "НЕДЕЛЯ $weekNumber"
    }

    fun shiftDaysEpochMs(
        epochMs: Long,
        deltaDays: Int,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): Long {
        val date = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(timeZone).date
        val target = if (deltaDays >= 0) {
            date.plus(deltaDays, DateTimeUnit.DAY)
        } else {
            date.minus(-deltaDays, DateTimeUnit.DAY)
        }
        return LocalDateTime(target, LocalTime(12, 0)).toInstant(timeZone).toEpochMilliseconds()
    }

    fun shiftMonthsEpochMs(
        epochMs: Long,
        deltaMonths: Int,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): Long {
        val date = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(timeZone).date
        val firstOfMonth = LocalDate(date.year, date.month, 1)
        val target = if (deltaMonths >= 0) {
            firstOfMonth.plus(deltaMonths, DateTimeUnit.MONTH)
        } else {
            firstOfMonth.minus(-deltaMonths, DateTimeUnit.MONTH)
        }
        return LocalDateTime(target, LocalTime(12, 0)).toInstant(timeZone).toEpochMilliseconds()
    }

    fun monthGridRangeEpochMs(
        epochMs: Long,
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): Pair<Long, Long> {
        val anchorDate = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(timeZone).date
        val firstOfMonth = LocalDate(anchorDate.year, anchorDate.month, 1)
        val gridStart = firstOfMonth.minus(dayOffsetFromMonday(firstOfMonth.dayOfWeek), DateTimeUnit.DAY)
        val gridEnd = gridStart.plus(42, DateTimeUnit.DAY)
        return gridStart.atStartOfDayIn(timeZone).toEpochMilliseconds() to
            (gridEnd.atStartOfDayIn(timeZone).toEpochMilliseconds() - 1L)
    }

    fun monthGrid(
        displayMonthAnchorEpochMs: Long,
        selectedDateEpochMs: Long,
        nowEpochMs: Long = Clock.System.now().toEpochMilliseconds(),
        datesWithMeals: Set<LocalDate> = emptySet(),
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): List<CalendarMonthDayUiModel> {
        val anchorDate = Instant.fromEpochMilliseconds(displayMonthAnchorEpochMs).toLocalDateTime(timeZone).date
        val selectedDate = Instant.fromEpochMilliseconds(selectedDateEpochMs).toLocalDateTime(timeZone).date
        val todayDate = Instant.fromEpochMilliseconds(nowEpochMs).toLocalDateTime(timeZone).date
        val firstOfMonth = LocalDate(anchorDate.year, anchorDate.month, 1)
        val gridStart = firstOfMonth.minus(dayOffsetFromMonday(firstOfMonth.dayOfWeek), DateTimeUnit.DAY)
        val nextMonthFirst = firstOfMonth.plus(1, DateTimeUnit.MONTH)
        val lastOfMonth = nextMonthFirst.minus(1, DateTimeUnit.DAY)
        val trailingDays = 6 - dayOffsetFromMonday(lastOfMonth.dayOfWeek)
        val totalCells = (firstOfMonth.dayOfWeek.let(::dayOffsetFromMonday)) + lastOfMonth.day + trailingDays

        return (0 until totalCells).map { offset ->
            val dayDate = gridStart.plus(offset, DateTimeUnit.DAY)
            val noonEpochMs = LocalDateTime(dayDate, LocalTime(12, 0)).toInstant(timeZone).toEpochMilliseconds()
            CalendarMonthDayUiModel(
                date = dayDate,
                dateEpochMs = noonEpochMs,
                dayNumberLabel = dayDate.day.toString(),
                isCurrentMonth = dayDate.month == anchorDate.month && dayDate.year == anchorDate.year,
                isSelected = dayDate == selectedDate,
                isToday = dayDate == todayDate,
                hasLoggedMeals = datesWithMeals.contains(dayDate),
            )
        }
    }

    /** «2 — 8 ноября 2026», с повторением месяца и года только там, где они различаются. */
    fun formatDateRange(from: LocalDate, to: LocalDate): String {
        val end = "${to.day} ${monthGenitive(to.month)} ${to.year}"
        return when {
            from == to -> end
            from.year != to.year -> "${from.day} ${monthGenitive(from.month)} ${from.year} — $end"
            from.month != to.month -> "${from.day} ${monthGenitive(from.month)} — $end"
            else -> "${from.day} — $end"
        }
    }

    fun addDays(date: LocalDate, days: Int): LocalDate = date.plus(days, DateTimeUnit.DAY)

    /** «2 ноября». */
    fun formatDayMonth(date: LocalDate): String = "${date.day} ${monthGenitive(date.month)}"

    /** «2 ноя». */
    fun formatDayMonthShort(date: LocalDate): String =
        "${date.day} ${monthGenitive(date.month).take(SHORT_MONTH_LENGTH)}"

    /** «1 дек, 3 дек, 8 дек»; длинный список сокращается до первой и последней даты. */
    fun formatDayList(dates: List<LocalDate>): String = if (dates.size <= MAX_LISTED_DATES) {
        dates.joinToString(", ") { formatDayMonthShort(it) }
    } else {
        "с ${formatDayMonthShort(dates.first())} по ${formatDayMonthShort(dates.last())}, дней: ${dates.size}"
    }

    /** Понедельник недели, в которую входит дата. */
    fun mondayOf(date: LocalDate): LocalDate = date.minus(dayOffsetFromMonday(date.dayOfWeek), DateTimeUnit.DAY)

    fun formatMonthTitle(date: LocalDate): String = "${monthNominative(date.month)} ${date.year}"

    /** «Пн, 2 ноября». */
    fun formatWeekDayTitle(date: LocalDate): String =
        "${shortDayOfWeek(date.dayOfWeek)}, ${date.day} ${monthGenitive(date.month)}"

    fun weekDayShort(date: LocalDate): String = shortDayOfWeek(date.dayOfWeek)

    fun monthShort(date: LocalDate): String = monthNominative(date.month).take(SHORT_MONTH_LENGTH).lowercase()

    private const val MAX_LISTED_DATES = 7
    private const val SHORT_MONTH_LENGTH = 3

    private fun dayOffsetFromMonday(dayOfWeek: DayOfWeek): Int = when (dayOfWeek) {
        DayOfWeek.MONDAY -> 0
        DayOfWeek.TUESDAY -> 1
        DayOfWeek.WEDNESDAY -> 2
        DayOfWeek.THURSDAY -> 3
        DayOfWeek.FRIDAY -> 4
        DayOfWeek.SATURDAY -> 5
        DayOfWeek.SUNDAY -> 6
    }

    private fun shortDayOfWeek(dayOfWeek: DayOfWeek): String = when (dayOfWeek) {
        DayOfWeek.MONDAY -> "Пн"
        DayOfWeek.TUESDAY -> "Вт"
        DayOfWeek.WEDNESDAY -> "Ср"
        DayOfWeek.THURSDAY -> "Чт"
        DayOfWeek.FRIDAY -> "Пт"
        DayOfWeek.SATURDAY -> "Сб"
        DayOfWeek.SUNDAY -> "Вс"
    }

    private fun monthNominative(month: Month): String = when (month) {
        Month.JANUARY -> "Январь"
        Month.FEBRUARY -> "Февраль"
        Month.MARCH -> "Март"
        Month.APRIL -> "Апрель"
        Month.MAY -> "Май"
        Month.JUNE -> "Июнь"
        Month.JULY -> "Июль"
        Month.AUGUST -> "Август"
        Month.SEPTEMBER -> "Сентябрь"
        Month.OCTOBER -> "Октябрь"
        Month.NOVEMBER -> "Ноябрь"
        Month.DECEMBER -> "Декабрь"
    }

    private fun monthGenitive(month: Month): String = when (month) {
        Month.JANUARY -> "января"
        Month.FEBRUARY -> "февраля"
        Month.MARCH -> "марта"
        Month.APRIL -> "апреля"
        Month.MAY -> "мая"
        Month.JUNE -> "июня"
        Month.JULY -> "июля"
        Month.AUGUST -> "августа"
        Month.SEPTEMBER -> "сентября"
        Month.OCTOBER -> "октября"
        Month.NOVEMBER -> "ноября"
        Month.DECEMBER -> "декабря"
    }
}
