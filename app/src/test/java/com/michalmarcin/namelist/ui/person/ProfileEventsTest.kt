package com.michalmarcin.namelist.ui.person

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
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
import com.michalmarcin.namelist.testutil.SampleData
import com.michalmarcin.namelist.ui.theme.NameListTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate

/** F41: the Details and Events tabs of a person, and a new event from the profile. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp-xxhdpi")
class ProfileEventsTest {

    @get:Rule
    val compose = createComposeRule()

    private val day = LocalDate.of(2026, 12, 13).toEpochDay()
    private val market = EventItem(Event(id = 7, day = day, title = "Christmas market", note = "Mulled wine"), listOf(Person(id = 3, name = "Peter Horváth")))

    private fun show(events: List<EventItem>, person: Person = SampleData.anna, onAdd: (Long) -> Unit = {}, onOpen: (Long) -> Unit = {}) {
        compose.setContent {
            NameListTheme(dynamicColor = false) {
                PersonDetailScreen(
                    state = PersonDetailUiState(person = person, isLoading = false, events = events),
                    onBack = {},
                    onEdit = {},
                    onDelete = {},
                    onAddEvent = onAdd,
                    onOpenEvent = onOpen,
                )
            }
        }
    }

    @Test
    fun detailsOpenFirstAndTheEventsTabShowsTheCount() {
        show(listOf(market))
        compose.onNodeWithTag("profileTab-details").assertIsSelected()
        compose.onNodeWithTag("profileEventCount", useUnmergedTree = true).assertTextEquals("1")
        compose.onNodeWithText("Christmas market").assertDoesNotExist()
    }

    @Test
    fun theEventsTabListsTheEventsWithTheOtherPeople() {
        var opened = 0L
        show(listOf(market), onOpen = { opened = it })
        compose.onNodeWithTag("profileTab-events").performClick()
        compose.onNodeWithText("DECEMBER 2026").assertIsDisplayed()
        compose.onNodeWithText("Christmas market").assertIsDisplayed()
        compose.onNodeWithText("Peter").assertIsDisplayed()
        compose.onNodeWithTag("event-7").performScrollTo().performClick()
        assertEquals(7L, opened)
    }

    @Test
    fun bothPlusButtonsStartAnEventWithThisPerson() {
        val added = mutableListOf<Long>()
        show(emptyList(), onAdd = { added += it })
        compose.onNodeWithTag("addEventForPerson").performClick()
        compose.onNodeWithTag("profileTab-events").performClick()
        compose.onNodeWithText("No events with Anna yet").assertIsDisplayed()
        compose.onNodeWithTag("addPersonEvent").performClick()
        assertEquals(listOf(2L, 2L), added)
    }

    @Test
    fun meHasNoEventsTabAndNoAddButton() {
        show(emptyList(), person = SampleData.anna.copy(name = "Me", isSelf = true))
        compose.onNodeWithTag("profileTabs").assertDoesNotExist()
        compose.onNodeWithTag("addEventForPerson").assertDoesNotExist()
    }
}
