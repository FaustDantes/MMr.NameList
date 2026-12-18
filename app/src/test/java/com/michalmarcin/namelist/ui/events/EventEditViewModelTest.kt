package com.michalmarcin.namelist.ui.events

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.michalmarcin.namelist.data.db.AppDatabase
import com.michalmarcin.namelist.data.db.Person
import com.michalmarcin.namelist.data.repo.EventDraft
import com.michalmarcin.namelist.data.repo.EventsRepository
import com.michalmarcin.namelist.data.repo.NoteMode
import com.michalmarcin.namelist.platform.VoicePlayer
import com.michalmarcin.namelist.platform.VoiceRecorder
import com.michalmarcin.namelist.platform.VoiceStore
import com.michalmarcin.namelist.testutil.MainDispatcherRule
import com.michalmarcin.namelist.testutil.await
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/** F36 to F40: the event form. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class EventEditViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = AppDatabase.build(context, inMemory = true)
    private val voices = VoiceStore(File(context.cacheDir, "voice-test").apply { deleteRecursively() })
    private val repo = EventsRepository(db.eventDao(), db.personDao(), deleteVoice = voices::delete)
    private val recorder = FakeRecorder()
    private val player = FakePlayer()
    private var clock = 0L
    private val store = ViewModelStore()

    @After
    fun close() {
        store.clear()
        // The form watches Room from the start. A Room result can still be on its way to the main dispatcher
        // when the scope ends; let it land before the rule resets Dispatchers.Main (CI saw that race once).
        Thread.sleep(SETTLE_MILLIS)
        db.close()
    }

    /** Through a ViewModelStore, so clearing it runs onCleared like leaving the screen. */
    private fun viewModel(id: Long = 0L, personId: Long = 0L): EventEditViewModel {
        val factory = viewModelFactory {
            initializer { EventEditViewModel(repo, voices, recorder, player, SavedStateHandle(mapOf("id" to id, "personId" to personId)), today = { TODAY }, clock = { clock }) }
        }
        return ViewModelProvider.create(store, factory)[EventEditViewModel::class]
    }

    @Test
    fun aNewEventStartsOnTodayAndNeedsANote() {
        val vm = viewModel()
        val state = vm.uiState.await { it.form.day == TODAY }
        assertTrue(state.isToday)
        assertFalse(state.canSave)
        vm.onNoteChange("Lunch with the team")
        assertTrue(vm.uiState.await { it.form.note.isNotEmpty() }.canSave)
        // No future days.
        vm.onDayChange(TODAY + 3)
        assertEquals(TODAY, form(vm).day)
        vm.onDayChange(TODAY - 2)
        assertFalse(vm.uiState.await { it.form.day == TODAY - 2 }.isToday)
    }

    @Test
    fun over400CharactersSaveIsOffAndTheNoticeShowsOncePerCrossing() {
        val vm = viewModel()
        vm.onNoteChange("a".repeat(400))
        var state = vm.uiState.await { it.form.note.length == 400 }
        assertTrue(state.canSave)
        assertEquals(0, state.form.limitNotice)
        vm.onNoteChange("a".repeat(405))
        state = vm.uiState.await { it.form.note.length == 405 }
        assertFalse(state.canSave)
        assertEquals(5, state.overBy)
        assertEquals(1, state.form.limitNotice)
        vm.onNoteChange("a".repeat(406))
        assertEquals(1, vm.uiState.await { it.form.note.length == 406 }.form.limitNotice)
        vm.onNoteChange("a".repeat(399))
        vm.onNoteChange("a".repeat(401))
        assertEquals(2, vm.uiState.await { it.form.note.length == 401 }.form.limitNotice)
        // Save does nothing while the note is too long.
        vm.save()
        assertFalse(form(vm).saved)
    }

    @Test
    fun aRecordedVoiceNoteIsSavedAndTheTextIsNot() {
        val vm = viewModel()
        vm.onNoteChange("this text is not saved")
        vm.startRecording()
        val recording = vm.uiState.await { it.form.recording }
        assertEquals(NoteMode.VOICE, recording.form.mode)
        assertFalse(recording.canSave)
        recorder.length = 42_000
        vm.stopRecording()
        val done = vm.uiState.await { !it.form.recording && it.form.voiceFile != null }
        val form = done.form
        assertEquals(42_000L, form.voiceMillis)
        assertTrue(done.canSave)
        vm.save()
        vm.uiState.await { it.form.saved }
        val event = runBlocking { repo.observeItems().first() }.single().event
        assertNull(event.note)
        assertEquals(form.voiceFile, event.voiceFile)
        // The saved file stays when the form closes.
        store.clear()
        assertTrue(voices.file(event.voiceFile!!).exists())
    }

    @Test
    fun takesThatAreNotSavedAreDeleted() {
        val vm = viewModel()
        vm.startRecording()
        vm.stopRecording()
        val first = vm.uiState.await { it.form.voiceFile != null }.form.voiceFile!!
        vm.startRecording()
        vm.stopRecording()
        val second = vm.uiState.await { it.form.voiceFile != null && it.form.voiceFile != first }.form.voiceFile!!
        // A new take replaces the earlier one at once.
        assertFalse(voices.file(first).exists())
        assertTrue(voices.file(second).exists())
        store.clear()
        assertFalse(voices.file(second).exists())
    }

    @Test
    fun aTooShortOrFailedRecordingGivesNoVoiceNote() {
        val vm = viewModel()
        recorder.length = 200
        vm.startRecording()
        vm.stopRecording()
        assertNull(form(vm).voiceFile)
        recorder.length = null
        vm.startRecording()
        vm.stopRecording()
        assertEquals(EventMessage.RECORD_FAILED, vm.uiState.await { it.form.message != null }.form.message)
        recorder.failOnStart = true
        vm.onMessageShown()
        vm.uiState.await { it.form.message == null }
        vm.startRecording()
        val state = vm.uiState.await { it.form.message != null }
        assertFalse(state.form.recording)
        assertEquals(EventMessage.RECORD_FAILED, state.form.message)
    }

    @Test
    fun aNewEventFromAProfileHasThatPerson() {
        val anna = runBlocking { db.personDao().insert(Person(name = "Anna", sortIndex = 1)) }
        val vm = viewModel(personId = anna)
        assertEquals(listOf("Anna"), vm.uiState.await { it.chosen.isNotEmpty() }.chosen.map { it.name })
        vm.onNoteChange("Lunch")
        vm.uiState.await { it.form.note == "Lunch" }
        vm.save()
        vm.uiState.await { it.form.saved }
        assertEquals(listOf(anna), runBlocking { repo.peopleOf(repo.observeItems().first().single().event.id) })
    }

    @Test
    fun anEventIsEditedWithItsPeople() {
        val anna = runBlocking { db.personDao().insert(Person(name = "Anna", sortIndex = 1)) }
        val peter = runBlocking { db.personDao().insert(Person(name = "Peter", sortIndex = 2)) }
        val id = runBlocking { repo.save(EventDraft(day = TODAY - 5, title = "Market", note = "Wine", peopleIds = listOf(anna))) }
        val vm = viewModel(id)
        vm.uiState.await { !it.form.isLoading && it.chosen.isNotEmpty() }
        val state = vm.uiState.await { it.choices.size == 2 && it.chosen.isNotEmpty() }
        assertEquals("Market", state.form.title)
        assertEquals(TODAY - 5, state.form.day)
        assertEquals(listOf("Anna"), state.chosen.map { it.name })
        assertEquals(listOf("Anna", "Peter"), state.choices.map { it.name })
        vm.onTogglePerson(peter)
        vm.onTogglePerson(anna)
        vm.save()
        vm.uiState.await { it.form.saved }
        assertEquals(listOf(peter), runBlocking { repo.peopleOf(id) })
    }

    /** The form state once the latest change has reached the UI state. */
    private fun form(vm: EventEditViewModel) = vm.uiState.await { true }.form

    private inner class FakeRecorder : VoiceRecorder {
        var length: Long? = 3_000
        var failOnStart = false
        private var file: File? = null

        override fun start(file: File) {
            if (failOnStart) throw IllegalStateException("no microphone")
            file.writeBytes(byteArrayOf(1, 2, 3))
            this.file = file
        }

        // Like the real recorder: stop ends the take; cancel only deletes a take that is still recording.
        override fun stop(): Long? = length.also {
            if (it == null) file?.delete()
            file = null
        }

        override fun cancel() {
            file?.delete()
            file = null
        }
    }

    private class FakePlayer : VoicePlayer {
        override fun play(file: File, onDone: () -> Unit) = Unit

        override fun stop() = Unit
    }

    private companion object {
        const val TODAY = 20_435L
        const val SETTLE_MILLIS = 200L
    }
}
