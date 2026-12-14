package com.michalmarcin.namelist.ui.events

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.michalmarcin.namelist.data.db.AppDatabase
import com.michalmarcin.namelist.data.repo.EventDraft
import com.michalmarcin.namelist.data.repo.EventsRepository
import com.michalmarcin.namelist.platform.EventsView
import com.michalmarcin.namelist.testutil.MainDispatcherRule
import com.michalmarcin.namelist.testutil.await
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

/** F37: list by month, calendar, search. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class EventsViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    private val db = AppDatabase.build(ApplicationProvider.getApplicationContext(), inMemory = true)
    private val repo = EventsRepository(db.eventDao(), db.personDao())
    private val today = LocalDate.of(2026, 12, 13).toEpochDay()

    @After
    fun close() = db.close()

    private fun seed() = runBlocking {
        repo.save(EventDraft(day = today, title = "Christmas market", note = "Mulled wine"))
        repo.save(EventDraft(day = LocalDate.of(2026, 12, 2).toEpochDay(), note = "Climbing gym"))
        repo.save(EventDraft(day = LocalDate.of(2026, 11, 21).toEpochDay(), note = "Workshop in Vienna"))
    }

    private fun viewModel() = EventsViewModel(repo, settings = null, today = { today }, dayLabel = { LocalDate.ofEpochDay(it).toString() })

    @Test
    fun theListIsGroupedByMonthTheNewestFirst() {
        seed()
        val vm = viewModel()
        val state = vm.uiState.await { it.total == 3 }
        assertEquals(2, state.groups.size)
        assertEquals(2, state.groups[0].items.size)
        assertEquals("Christmas market", state.groups[0].items[0].event.title)
        assertEquals(EventsView.LIST, state.view)
    }

    @Test
    fun searchFiltersAndTellsWhenNothingMatches() {
        seed()
        val vm = viewModel()
        vm.onQueryChange("vienna")
        assertEquals(1, vm.uiState.await { it.query == "vienna" && !it.isLoading }.items.size)
        vm.onQueryChange("2026-12-02")
        assertEquals("Climbing gym", vm.uiState.await { it.query == "2026-12-02" }.items.single().event.note)
        vm.onQueryChange("badminton")
        assertTrue(vm.uiState.await { it.query == "badminton" }.showNoMatches)
    }

    @Test
    fun theCalendarShowsDotsAndTheEventsOfTheSelectedDay() {
        seed()
        val vm = viewModel()
        vm.onViewChange(EventsView.CALENDAR)
        var state = vm.uiState.await { it.view == EventsView.CALENDAR && it.total == 3 }
        assertEquals(YearMonth.of(2026, 12), state.calendar!!.month)
        assertEquals(setOf(2, 13), state.calendar!!.eventDays)
        assertEquals("Christmas market", state.dayItems.single().event.title)
        assertFalse(state.canGoNext)
        vm.onNextMonth()
        vm.onPreviousMonth()
        state = vm.uiState.await { it.calendar?.month == YearMonth.of(2026, 11) }
        assertEquals(setOf(21), state.calendar!!.eventDays)
        assertTrue(state.canGoNext)
        vm.onSelectDay(LocalDate.of(2026, 11, 21).toEpochDay())
        assertEquals("Workshop in Vienna", vm.uiState.await { it.dayItems.isNotEmpty() && it.selectedDay != today }.dayItems.single().event.note)
    }

    @Test
    fun noEventsShowsTheEmptyState() {
        assertTrue(viewModel().uiState.await { !it.isLoading }.showEmpty)
    }
}
