package com.michalmarcin.namelist.e2e

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until

/** Smoke tests run on every push to dev; the rest run before a release (ADR-045). */
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION)
annotation class Smoke

/**
 * Steps a user takes, written once for all end-to-end tests. Each test starts with an empty app
 * (the test orchestrator clears the app data), so the welcome dialog shows first.
 */
class Robot(private val compose: ComposeTestRule) {
    val device: UiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    fun hasTag(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    fun hasText(text: String, substring: Boolean = false) =
        compose.onAllNodesWithText(text, substring = substring, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    fun waitForTag(tag: String, timeout: Long = TIMEOUT) = compose.waitUntil(timeout) { hasTag(tag) }

    fun waitForText(text: String, substring: Boolean = false, timeout: Long = TIMEOUT) =
        compose.waitUntil(timeout) { hasText(text, substring) }

    fun waitUntilGone(text: String, timeout: Long = TIMEOUT) = compose.waitUntil(timeout) { !hasText(text) }

    fun tag(tag: String): SemanticsNodeInteraction = compose.onNodeWithTag(tag)

    fun text(text: String, substring: Boolean = false): SemanticsNodeInteraction = compose.onNodeWithText(text, substring = substring)

    fun click(tag: String) {
        waitForTag(tag)
        compose.onNodeWithTag(tag).performScrollToIfNeeded().performClick()
        compose.waitForIdle()
    }

    fun type(tag: String, value: String) {
        waitForTag(tag)
        compose.onNodeWithTag(tag).performScrollToIfNeeded().performTextInput(value)
    }

    /** First start: the welcome dialog, then the empty People list. */
    fun start() {
        waitForTag("introConfirm")
        click("introConfirm")
        waitForTag("addPerson")
    }

    fun addPerson(name: String, spark: String? = null) {
        click("addPerson")
        type("nameField", name)
        spark?.let { type("askAboutField", it) }
        click("save")
        waitForTag("addPerson")
        waitForText(name)
    }

    fun openPerson(name: String) {
        waitForText(name)
        compose.onNodeWithText(name).performClick()
        waitForTag("profileTabs")
    }

    fun openEvents() {
        click("section-events")
        waitForTag("addEvent")
    }

    fun back() {
        device.pressBack()
        compose.waitForIdle()
    }

    /** The system asks for the microphone. [allow] taps "While using the app", else "Don't allow". */
    fun answerMicrophone(allow: Boolean) {
        val ids = if (allow) {
            listOf("permission_allow_foreground_only_button", "permission_allow_button", "permission_allow_one_time_button")
        } else {
            listOf("permission_deny_button", "permission_deny_and_dont_ask_again_button")
        }
        device.wait(Until.hasObject(By.pkg(PERMISSION_PACKAGE)), TIMEOUT)
        val button = ids.firstNotNullOfOrNull { device.findObject(By.res(PERMISSION_PACKAGE, it)) }
            ?: error("No permission button ${ids.joinToString()} on the screen")
        button.click()
        device.waitForIdle()
    }

    private fun SemanticsNodeInteraction.performScrollToIfNeeded(): SemanticsNodeInteraction =
        runCatching { performScrollTo() }.getOrDefault(this) // not every node is in a scrolling container

    companion object {
        const val TIMEOUT = 10_000L
        private const val PERMISSION_PACKAGE = "com.android.permissioncontroller"

        /** A node whose test tag starts with [prefix], for tags with database ids in them. */
        fun tagStartsWith(prefix: String) = SemanticsMatcher("test tag starts with $prefix") {
            it.config.getOrElseNullable(SemanticsProperties.TestTag) { null }?.startsWith(prefix) == true
        }
    }
}
