package com.michalmarcin.namelist.e2e

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextClearance
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.michalmarcin.namelist.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** E2E 1 to 5: the main paths, on every push to dev (ADR-045). */
@Smoke
@RunWith(AndroidJUnit4::class)
class SmokeTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val robot = Robot(compose)

    @Test
    fun e01_theWelcomeDialogShowsOnlyOnce() {
        robot.start()
        compose.activityRule.scenario.recreate()
        robot.waitForTag("addPerson")
        check(!robot.hasTag("intro")) { "The welcome dialog came back" }
    }

    @Test
    fun e02_addAPersonAndFindThemBySearch() {
        robot.start()
        robot.addPerson("Anna Nováková", spark = "Her dog Max")
        robot.addPerson("Peter Horváth")
        robot.type("search", "dog max")
        robot.waitUntilGone("Peter Horváth")
        robot.waitForText("Anna Nováková")
    }

    @Test
    fun e03_aTextEventWarnsOver400CharactersAndShowsInListAndCalendar() {
        robot.start()
        robot.openEvents()
        robot.click("addEvent")
        robot.waitForTag("todayTag")
        robot.type("eventNote", "a".repeat(405))
        robot.waitForTag("noteTooLong")
        robot.tag("saveEvent").assertIsNotEnabled()
        robot.waitForText("A note can have 400 characters at most.")
        compose.onNodeWithTag("eventNote").performTextClearance()
        robot.type("eventNote", "Christmas market with Anna")
        robot.click("saveEvent")
        robot.waitForTag("eventList")
        robot.waitForText("Christmas market with Anna")
        robot.click("viewMenu")
        robot.click("view-calendar")
        robot.waitForTag("calendar")
        robot.waitForText("Christmas market with Anna")
    }

    @Test
    fun e04_anEventFromAProfileHasThePersonAndShowsInTheirEventsTab() {
        robot.start()
        robot.addPerson("Anna Nováková")
        robot.openPerson("Anna Nováková")
        robot.click("addEventForPerson")
        robot.waitForTag("eventNote")
        robot.waitForText("Anna Nováková")
        robot.type("eventNote", "Lunch at the market")
        robot.click("saveEvent")
        robot.waitForTag("profileTabs")
        robot.click("profileTab-events")
        robot.waitForText("Lunch at the market")
        compose.onNodeWithTag("profileEventCount", useUnmergedTree = true).assertTextEquals("1")
    }

    @Test
    fun e05_recordAndSaveAVoiceNote() {
        robot.start()
        robot.openEvents()
        robot.click("addEvent")
        robot.click("mode-voice")
        robot.click("record")
        robot.answerMicrophone(allow = true)
        robot.waitForTag("stopRecording")
        Thread.sleep(3_000)
        robot.click("stopRecording")
        robot.waitForTag("voiceLength")
        robot.click("saveEvent")
        robot.waitForText("Voice note · 0:0", substring = true)
    }
}
