package com.michalmarcin.namelist.ui.events

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

/**
 * One month of the events calendar (F37). Days are 1 to [days]; [leadingBlanks] empty cells come before day 1,
 * so the first column is the first day of the week in the user's language (Monday in Czech and Slovak).
 */
data class CalendarMonth(
    val month: YearMonth,
    val title: String,
    val weekdays: List<String>,
    val leadingBlanks: Int,
    val days: Int,
    /** Days of this month that have at least one event. */
    val eventDays: Set<Int>,
    /** Today's day of the month, when today is in this month. */
    val today: Int?,
) {
    fun epochDay(day: Int): Long = month.atDay(day).toEpochDay()
}

fun calendarMonth(month: YearMonth, eventDays: Collection<Long>, today: Long, locale: Locale = Locale.getDefault()): CalendarMonth {
    val firstDay = WeekFields.of(locale).firstDayOfWeek
    val weekdays = (0 until 7).map { firstDay.plus(it.toLong()) }
    val leading = (month.atDay(1).dayOfWeek.value - firstDay.value + 7) % 7
    val todayDate = LocalDate.ofEpochDay(today)
    return CalendarMonth(
        month = month,
        title = monthTitle(month, locale),
        weekdays = weekdays.map { it.label(locale) },
        leadingBlanks = leading,
        days = month.lengthOfMonth(),
        eventDays = eventDays.map(LocalDate::ofEpochDay).filter { YearMonth.from(it) == month }.map { it.dayOfMonth }.toSet(),
        today = todayDate.dayOfMonth.takeIf { YearMonth.from(todayDate) == month },
    )
}

/** "December 2026", "prosinec 2026": the stand-alone month name, with a capital first letter. */
fun monthTitle(month: YearMonth, locale: Locale = Locale.getDefault()): String =
    month.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale)).replaceFirstChar { it.titlecase(locale) }

private fun DayOfWeek.label(locale: Locale): String = getDisplayName(TextStyle.SHORT_STANDALONE, locale)

/** "Sun" for the list rows. */
fun weekdayShort(epochDay: Long, locale: Locale = Locale.getDefault()): String =
    LocalDate.ofEpochDay(epochDay).dayOfWeek.getDisplayName(TextStyle.SHORT, locale)

/** "Sunday, 13 December 2026" for the form and the detail screen. */
fun dayLong(epochDay: Long, locale: Locale = Locale.getDefault()): String =
    LocalDate.ofEpochDay(epochDay).format(DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.FULL).withLocale(locale))
