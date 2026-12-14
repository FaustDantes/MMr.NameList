package com.michalmarcin.namelist.ui.events

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.michalmarcin.namelist.data.db.Event
import com.michalmarcin.namelist.data.db.Person
import com.michalmarcin.namelist.data.repo.EventItem
import com.michalmarcin.namelist.data.repo.NoteMode
import com.michalmarcin.namelist.platform.EventsView
import com.michalmarcin.namelist.ui.theme.NameListTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp-xxhdpi")
class EventsScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 12, 13).toEpochDay()
    private val market = EventItem(
        Event(id = 1, day = today, title = "Christmas market", note = "Mulled wine with Anna"),
        listOf(Person(id = 2, name = "Anna Nováková"), Person(id = 3, name = "Peter Horváth"), Person(id = 4, name = "Eva Malá")),
    )
    private val lunch = EventItem(Event(id = 2, day = today - 5, voiceFile = "a.m4a", voiceMillis = 42_000), emptyList())

    private fun listState() = EventsUiState(
        items = listOf(market, lunch),
        groups = listOf(MonthGroup("December 2026", listOf(market, lunch))),
        calendar = calendarMonth(YearMonth.of(2026, 12), listOf(today, today - 5), today, Locale.US),
        selectedDay = today,
        dayItems = listOf(market),
        total = 2,
        isLoading = false,
    )

    @Test
    fun theListShowsTitlesVoiceNotesAndPeople() {
        var opened = 0L
        compose.setContent {
            NameListTheme(dynamicColor = false) { EventsScreen(listState(), onAddEvent = {}, onOpenEvent = { opened = it }) }
        }
        compose.onNodeWithText("2 events").assertIsDisplayed()
        compose.onNodeWithText("DECEMBER 2026").assertIsDisplayed()
        compose.onNodeWithText("Christmas market").assertIsDisplayed()
        compose.onNodeWithText("Mulled wine with Anna").assertIsDisplayed()
        compose.onNodeWithText("Anna, Peter, +1").assertIsDisplayed()
        // A voice note without a title.
        compose.onNodeWithText("Voice note · 0:42").assertIsDisplayed()
        compose.onNodeWithTag("event-2").performClick()
        assertEquals(2L, opened)
    }

    @Test
    fun theCalendarShowsDotsAndTheDayEvents() {
        var picked = 0L
        compose.setContent {
            NameListTheme(dynamicColor = false) {
                EventsScreen(listState().copy(view = EventsView.CALENDAR), onAddEvent = {}, onOpenEvent = {}, onSelectDay = { picked = it })
            }
        }
        compose.onNodeWithTag("calendarTitle").assertTextEquals("December 2026")
        compose.onNodeWithTag("dot-13", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("dot-8", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("dot-9", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("nextMonth").assertIsNotEnabled()
        compose.onNodeWithTag("day-8").performClick()
        assertEquals(today - 5, picked)
        compose.onNodeWithText("Christmas market").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun withoutEventsTheEmptyStateShowsAndTabsSwitch() {
        var people = 0
        compose.setContent {
            NameListTheme(dynamicColor = false) {
                EventsScreen(EventsUiState(isLoading = false), onAddEvent = {}, onOpenEvent = {}, onPeople = { people++ })
            }
        }
        compose.onNodeWithText("No events yet").assertIsDisplayed()
        compose.onNodeWithTag("section-people").performClick()
        assertEquals(1, people)
    }

    private fun form(note: String = "", mode: NoteMode = NoteMode.TEXT, voice: String? = null) = EventEditUiState(
        form = EventForm(isLoading = false, day = today, note = note, mode = mode, voiceFile = voice, voiceMillis = voice?.let { 42_000L }),
        today = today,
    )

    @Test
    fun theFormStartsOnTodayAndCountsCharacters() {
        compose.setContent {
            NameListTheme(dynamicColor = false) { EventEditScreen(form("Lunch"), onBack = {}, onSave = {}) }
        }
        compose.onNodeWithTag("todayTag", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Sunday, December 13, 2026").assertIsDisplayed()
        compose.onNodeWithTag("noteCounter", useUnmergedTree = true).assertTextEquals("5 / 400")
        compose.onNodeWithTag("saveEvent").assertIsEnabled()
    }

    @Test
    fun overTheLimitTheFormWarnsAndSaveIsOff() {
        compose.setContent {
            NameListTheme(dynamicColor = false) { EventEditScreen(form("a".repeat(412)), onBack = {}, onSave = {}) }
        }
        compose.onNodeWithTag("noteCounter", useUnmergedTree = true).assertTextEquals("412 / 400")
        compose.onNodeWithText("The note is 12 characters too long. Shorten it to save.").assertExists()
        compose.onNodeWithTag("saveEvent").assertIsNotEnabled()
    }

    @Test
    fun theVoicePanelRecordsAndPlays() {
        var record = 0
        compose.setContent {
            NameListTheme(dynamicColor = false) { EventEditScreen(form(mode = NoteMode.VOICE), onBack = {}, onSave = {}, onRecord = { record++ }) }
        }
        compose.onNodeWithTag("saveEvent").assertIsNotEnabled()
        compose.onNodeWithTag("record").performClick()
        assertEquals(1, record)
    }

    @Test
    fun aRecordedVoiceNoteCanBeSaved() {
        var played = 0
        compose.setContent {
            NameListTheme(dynamicColor = false) {
                EventEditScreen(form(mode = NoteMode.VOICE, voice = "a.m4a"), onBack = {}, onSave = {}, onTogglePlay = { played++ })
            }
        }
        compose.onNodeWithTag("voiceLength", useUnmergedTree = true).assertTextEquals("0:42")
        compose.onNodeWithTag("playVoice").performClick()
        assertEquals(1, played)
        compose.onNodeWithTag("saveEvent").assertIsEnabled()
    }

    @Test
    fun thePickerTogglesPeople() {
        val toggled = mutableListOf<Long>()
        compose.setContent {
            NameListTheme(dynamicColor = false) {
                PeoplePickerContent(listOf(Person(id = 2, name = "Anna"), Person(id = 3, name = "Peter")), setOf(2L), { toggled += it }, {})
            }
        }
        compose.onNodeWithTag("pick-3").performClick()
        assertEquals(listOf(3L), toggled)
    }

    @Test
    fun theDetailShowsTheNoteAndThePeople() {
        var person = 0L
        compose.setContent {
            NameListTheme(dynamicColor = false) {
                EventDetailScreen(EventDetailUiState(item = market, isLoading = false), onBack = {}, onEdit = {}, onDelete = {}, onOpenPerson = { person = it })
            }
        }
        compose.onNodeWithText("Christmas market").assertIsDisplayed()
        compose.onNodeWithText("Mulled wine with Anna").assertIsDisplayed()
        compose.onNodeWithText("PEOPLE (3)").assertIsDisplayed()
        compose.onNodeWithTag("eventPerson-3").performClick()
        assertEquals(3L, person)
    }
}
