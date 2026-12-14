package com.michalmarcin.namelist.ui.events

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/** F37: the month grid. 1 December 2026 is a Tuesday. */
class CalendarTest {

    private val december = YearMonth.of(2026, 12)
    private val today = LocalDate.of(2026, 12, 13).toEpochDay()

    @Test
    fun weeksStartOnMondayInCzechAndSlovak() {
        val month = calendarMonth(december, emptyList(), today, Locale.forLanguageTag("cs-CZ"))
        assertEquals(1, month.leadingBlanks)
        assertEquals(31, month.days)
        assertEquals(13, month.today)
        assertEquals(7, month.weekdays.size)
        assertEquals("Prosinec 2026", month.title)
        assertEquals(1, calendarMonth(december, emptyList(), today, Locale.forLanguageTag("sk-SK")).leadingBlanks)
    }

    @Test
    fun weeksStartOnSundayInTheUs() {
        assertEquals(2, calendarMonth(december, emptyList(), today, Locale.US).leadingBlanks)
        assertEquals("December 2026", monthTitle(december, Locale.US))
    }

    @Test
    fun onlyDaysOfThisMonthGetADot() {
        val days = listOf(LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 13), LocalDate.of(2026, 11, 21)).map { it.toEpochDay() }
        val month = calendarMonth(december, days, today, Locale.US)
        assertEquals(setOf(2, 13), month.eventDays)
        assertEquals(LocalDate.of(2026, 12, 2).toEpochDay(), month.epochDay(2))
        assertNull(calendarMonth(YearMonth.of(2026, 11), days, today, Locale.US).today)
    }
}
