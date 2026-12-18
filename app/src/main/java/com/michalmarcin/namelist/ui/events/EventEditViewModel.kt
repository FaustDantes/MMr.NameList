package com.michalmarcin.namelist.ui.events

import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.michalmarcin.namelist.data.db.Person
import com.michalmarcin.namelist.data.repo.EventDraft
import com.michalmarcin.namelist.data.repo.EventRules
import com.michalmarcin.namelist.data.repo.EventsRepository
import com.michalmarcin.namelist.data.repo.NoteMode
import com.michalmarcin.namelist.platform.VoicePlayer
import com.michalmarcin.namelist.platform.VoiceRecorder
import com.michalmarcin.namelist.platform.VoiceStore
import com.michalmarcin.namelist.ui.person.todayEpochDay
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class EventMessage { MIC_DENIED, RECORD_FAILED, PLAY_FAILED }

/** The form. The people lists come from the database; everything else is what the user typed. */
data class EventForm(
    val isNew: Boolean = true,
    val isLoading: Boolean = true,
    val day: Long = 0,
    val title: String = "",
    val note: String = "",
    val mode: NoteMode = NoteMode.TEXT,
    val voiceFile: String? = null,
    val voiceMillis: Long? = null,
    val recording: Boolean = false,
    val elapsedMillis: Long = 0,
    val playing: Boolean = false,
    val peopleIds: List<Long> = emptyList(),
    val message: EventMessage? = null,
    /** Goes up each time the note passes 400 characters, so the screen shows the notice once per time (F38). */
    val limitNotice: Int = 0,
    val saved: Boolean = false,
)

data class EventEditUiState(
    val form: EventForm = EventForm(),
    val today: Long = 0,
    /** The people at the event, in the order they were added. */
    val chosen: List<Person> = emptyList(),
    /** Everyone the user can add. */
    val choices: List<Person> = emptyList(),
) {
    val isToday: Boolean get() = form.day == today
    val overBy: Int get() = EventRules.overBy(form.note)
    val canSave: Boolean get() = !form.isLoading && !form.recording && EventRules.canSave(form.mode, form.note, form.voiceFile)
}

/**
 * New and edit form of an event (F36 to F40). The day starts as today. A text note has at most 400 characters;
 * over the limit the form warns and Save is off. A voice note (up to two minutes) replaces the text note.
 * Voice files recorded here and not saved are deleted when the form closes.
 */
class EventEditViewModel(
    private val repository: EventsRepository,
    private val voices: VoiceStore,
    private val recorder: VoiceRecorder,
    private val player: VoicePlayer,
    handle: SavedStateHandle,
    private val today: () -> Long = ::todayEpochDay,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) : ViewModel() {

    private val id: Long = handle.get<Long>("id") ?: 0L
    /** F41: a new event started from a person's profile has that person already. */
    private val startPerson: Long = handle.get<Long>("personId") ?: 0L
    private val form = MutableStateFlow(
        EventForm(
            isNew = id == 0L,
            isLoading = id != 0L,
            day = today(),
            peopleIds = if (id == 0L && startPerson != 0L) listOf(startPerson) else emptyList(),
        ),
    )

    /** Files recorded in this form and not saved yet. */
    private val pending = mutableSetOf<String>()
    private var recordingName: String? = null
    private var ticker: Job? = null
    private var startedAt = 0L

    val uiState: StateFlow<EventEditUiState> =
        combine(form, repository.observeEveryone().onStart { emit(emptyList()) }, repository.observeChoices().onStart { emit(emptyList()) }) { f, everyone, choices ->
            val byId = everyone.associateBy { it.id }
            EventEditUiState(form = f, today = today(), chosen = f.peopleIds.mapNotNull(byId::get), choices = choices)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, EventEditUiState(form = form.value, today = today()))

    init {
        if (id != 0L) {
            viewModelScope.launch {
                val event = repository.get(id)
                val people = repository.peopleOf(id)
                form.update {
                    if (event == null) {
                        it.copy(isLoading = false, isNew = true)
                    } else {
                        it.copy(
                            isLoading = false,
                            day = event.day,
                            title = event.title.orEmpty(),
                            note = event.note.orEmpty(),
                            mode = if (event.voiceFile != null) NoteMode.VOICE else NoteMode.TEXT,
                            voiceFile = event.voiceFile,
                            voiceMillis = event.voiceMillis,
                            peopleIds = people,
                        )
                    }
                }
            }
        }
    }

    fun onTitleChange(value: String) = form.update { it.copy(title = value) }

    /** F38: no future days. */
    fun onDayChange(epochDay: Long) = form.update { it.copy(day = epochDay.coerceAtMost(today())) }

    fun onNoteChange(value: String) = form.update {
        val crossed = it.note.length <= EventRules.NOTE_MAX && value.length > EventRules.NOTE_MAX
        it.copy(note = value, limitNotice = if (crossed) it.limitNotice + 1 else it.limitNotice)
    }

    fun onModeChange(mode: NoteMode) {
        if (form.value.recording) stopRecording()
        stopPlaying()
        form.update { it.copy(mode = mode) }
    }

    fun onTogglePerson(personId: Long) = form.update {
        it.copy(peopleIds = if (personId in it.peopleIds) it.peopleIds - personId else it.peopleIds + personId)
    }

    fun onMicDenied() = form.update { it.copy(message = EventMessage.MIC_DENIED) }

    fun onMessageShown() = form.update { it.copy(message = null) }

    /** Call only with the microphone permission. */
    fun startRecording() {
        if (form.value.recording) return
        stopPlaying()
        val name = voices.newName()
        try {
            recorder.start(voices.file(name))
        } catch (e: Exception) {
            form.update { it.copy(message = EventMessage.RECORD_FAILED) }
            return
        }
        pending += name
        startedAt = clock()
        form.update { it.copy(recording = true, elapsedMillis = 0, mode = NoteMode.VOICE) }
        recordingName = name
        ticker = viewModelScope.launch {
            while (isActive) {
                delay(TICK_MILLIS)
                val elapsed = clock() - startedAt
                form.update { it.copy(elapsedMillis = elapsed.coerceAtMost(EventRules.VOICE_MAX_MILLIS)) }
                if (elapsed >= EventRules.VOICE_MAX_MILLIS) {
                    stopRecording()
                    break
                }
            }
        }
    }

    fun stopRecording() {
        val name = recordingName ?: return
        recordingName = null
        ticker?.cancel()
        ticker = null
        val millis = recorder.stop()
        if (millis == null || millis < MIN_VOICE_MILLIS) {
            voices.delete(name)
            pending -= name
            form.update { it.copy(recording = false, message = if (millis == null) EventMessage.RECORD_FAILED else it.message) }
            return
        }
        val previous = form.value.voiceFile
        // An earlier take from this form is not needed any more; the saved file goes only when the event is saved.
        if (previous != null && previous in pending) {
            voices.delete(previous)
            pending -= previous
        }
        form.update { it.copy(recording = false, voiceFile = name, voiceMillis = millis, elapsedMillis = millis) }
    }

    fun deleteVoice() {
        stopPlaying()
        val name = form.value.voiceFile ?: return
        if (name in pending) {
            voices.delete(name)
            pending -= name
        }
        form.update { it.copy(voiceFile = null, voiceMillis = null) }
    }

    fun togglePlay() {
        if (form.value.playing) {
            stopPlaying()
            return
        }
        val name = form.value.voiceFile ?: return
        try {
            player.play(voices.file(name)) { form.update { it.copy(playing = false) } }
            form.update { it.copy(playing = true) }
        } catch (e: Exception) {
            form.update { it.copy(playing = false, message = EventMessage.PLAY_FAILED) }
        }
    }

    private fun stopPlaying() {
        player.stop()
        form.update { it.copy(playing = false) }
    }

    fun save() {
        val state = uiState.value.copy(form = form.value)
        if (!state.canSave) return
        val f = state.form
        stopPlaying()
        val voice = if (f.mode == NoteMode.VOICE) f.voiceFile else null
        viewModelScope.launch {
            repository.save(
                EventDraft(
                    id = if (f.isNew) 0L else id,
                    day = f.day,
                    title = f.title,
                    note = if (f.mode == NoteMode.TEXT) f.note else null,
                    voiceFile = voice,
                    voiceMillis = if (voice != null) f.voiceMillis else null,
                    peopleIds = f.peopleIds,
                ),
            )
            voice?.let { pending -= it }
            form.update { it.copy(saved = true) }
        }
    }

    override fun onCleared() {
        ticker?.cancel()
        recorder.cancel()
        player.stop()
        // Takes the user did not save.
        pending.forEach(voices::delete)
        pending.clear()
    }

    private companion object {
        const val TICK_MILLIS = 200L

        /** A tap on Stop right after Record gives no usable note. */
        const val MIN_VOICE_MILLIS = 500L
    }
}
