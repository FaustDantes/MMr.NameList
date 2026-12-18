package com.michalmarcin.namelist.e2e

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.michalmarcin.namelist.MainActivity
import com.michalmarcin.namelist.data.repo.EventRules
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** E2E 6 to 15: before a release (ADR-045). */
@RunWith(AndroidJUnit4::class)
class FullTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val robot = Robot(compose)

    @Test
    fun e06_withoutTheMicrophoneTextNotesStillWork() {
        robot.start()
        robot.openEvents()
        robot.click("addEvent")
        robot.click("mode-voice")
        robot.click("record")
        robot.answerMicrophone(allow = false)
        robot.waitForText("Microphone access is off", substring = true)
        robot.click("mode-text")
        robot.type("eventNote", "Written instead")
        robot.click("saveEvent")
        robot.waitForText("Written instead")
    }

    @Test
    fun e07_recordingStopsByItselfAtTwoMinutes() {
        robot.start()
        robot.openEvents()
        robot.click("addEvent")
        robot.click("mode-voice")
        robot.click("record")
        robot.answerMicrophone(allow = true)
        robot.waitForTag("stopRecording")
        robot.waitForTag("voiceLength", timeout = EventRules.VOICE_MAX_MILLIS + 20_000)
        robot.tag("voiceLength").assertTextEquals("2:00")
    }

    @Test
    fun e08_theDayCanBeChangedAndSetBackToToday() {
        robot.start()
        robot.openEvents()
        robot.click("addEvent")
        robot.waitForTag("todayTag")
        robot.click("eventDay")
        robot.click("pickToday")
        robot.waitForTag("todayTag")
    }

    @Test
    fun e09_deletingAPersonKeepsTheirEvent() {
        robot.start()
        robot.addPerson("Anna Nováková")
        robot.openPerson("Anna Nováková")
        robot.click("addEventForPerson")
        robot.type("eventNote", "Climbing gym")
        robot.click("saveEvent")
        robot.waitForTag("profileTabs")
        robot.click("delete")
        robot.click("confirmDelete")
        robot.waitForTag("addPerson")
        robot.openEvents()
        robot.waitForText("Climbing gym")
        check(!robot.hasText("Anna", substring = true)) { "The deleted person is still on the event" }
    }

    @Test
    fun e10_archiveAndRestoreAPerson() {
        robot.start()
        robot.addPerson("Martin Novák")
        compose.onNodeWithText("Martin Novák").performTouchInput { longClick() }
        robot.click("bulkArchive")
        robot.waitUntilGone("Martin Novák")
        robot.click("settings")
        robot.click("archiveButton")
        robot.waitForText("Martin Novák")
        compose.onNode(Robot.tagStartsWith("restore-")).performClick()
        robot.back()
        robot.back()
        robot.waitForText("Martin Novák")
    }

    @Test
    fun e11_aLearningRoundIsSavedWithTheScore() {
        robot.start()
        listOf("Anna" to "Her dog Max", "Peter" to "Builds a cabin", "Eva" to "Twins at school").forEach { (name, spark) ->
            robot.addPerson(name, spark)
        }
        robot.click("learn")
        repeat(3) {
            robot.click("learnCard")
            robot.click("learnKnew")
        }
        robot.waitForTag("learnResult")
        robot.tag("learnScore").assertTextEquals("3 of 3")
        robot.waitForText("Your first round")
    }

    @Test
    fun e14_theAppSpeaksSlovak() {
        robot.start()
        robot.click("settings")
        robot.click("languageButton")
        robot.click("language-SLOVAK")
        robot.back()
        robot.waitForText("Ľudia")
        robot.waitForText("Udalosti")
    }

    @Test
    fun e15_theEventFormKeepsItsTextWhenTheScreenIsRebuilt() {
        robot.start()
        robot.openEvents()
        robot.click("addEvent")
        robot.type("eventTitle", "Market")
        robot.type("eventNote", "Mulled wine")
        compose.activityRule.scenario.recreate()
        robot.waitForText("Mulled wine")
        robot.waitForText("Market")
    }
}
