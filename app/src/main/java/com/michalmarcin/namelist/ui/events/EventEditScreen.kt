package com.michalmarcin.namelist.ui.events

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.michalmarcin.namelist.R
import com.michalmarcin.namelist.data.db.Person
import com.michalmarcin.namelist.data.repo.EventRules
import com.michalmarcin.namelist.data.repo.NoteMode
import com.michalmarcin.namelist.ui.AppViewModelFactory
import com.michalmarcin.namelist.ui.components.lineFieldColors
import com.michalmarcin.namelist.ui.person.epochDayToPickerMillis
import com.michalmarcin.namelist.ui.person.pickerMillisToEpochDay

@Composable
fun EventEditRoute(
    onDone: () -> Unit,
    viewModel: EventEditViewModel = viewModel(factory = AppViewModelFactory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(state.form.saved) { if (state.form.saved) onDone() }
    // F39: the microphone permission is asked the first time the user records.
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.startRecording() else viewModel.onMicDenied()
    }
    EventEditScreen(
        state = state,
        onBack = onDone,
        onSave = viewModel::save,
        onTitleChange = viewModel::onTitleChange,
        onDayChange = viewModel::onDayChange,
        onNoteChange = viewModel::onNoteChange,
        onModeChange = viewModel::onModeChange,
        onRecord = {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (granted) viewModel.startRecording() else askMic.launch(Manifest.permission.RECORD_AUDIO)
        },
        onStopRecording = viewModel::stopRecording,
        onTogglePlay = viewModel::togglePlay,
        onDeleteVoice = viewModel::deleteVoice,
        onTogglePerson = viewModel::onTogglePerson,
        onMessageShown = viewModel::onMessageShown,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventEditScreen(
    state: EventEditUiState,
    onBack: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
    onTitleChange: (String) -> Unit = {},
    onDayChange: (Long) -> Unit = {},
    onNoteChange: (String) -> Unit = {},
    onModeChange: (NoteMode) -> Unit = {},
    onRecord: () -> Unit = {},
    onStopRecording: () -> Unit = {},
    onTogglePlay: () -> Unit = {},
    onDeleteVoice: () -> Unit = {},
    onTogglePerson: (Long) -> Unit = {},
    onMessageShown: () -> Unit = {},
) {
    val form = state.form
    val snackbar = remember { SnackbarHostState() }
    var picking by rememberSaveable { mutableStateOf(false) }
    var choosingPeople by rememberSaveable { mutableStateOf(false) }

    // F38: a short notice when the note passes 400 characters, with a way to record instead.
    val limitText = stringResource(R.string.event_limit_notice, EventRules.NOTE_MAX)
    val recordText = stringResource(R.string.event_record_voice)
    LaunchedEffect(form.limitNotice) {
        if (form.limitNotice > 0) {
            val result = snackbar.showSnackbar(limitText, actionLabel = recordText, duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) onModeChange(NoteMode.VOICE)
        }
    }
    val messageText = form.message?.let {
        stringResource(
            when (it) {
                EventMessage.MIC_DENIED -> R.string.event_mic_denied
                EventMessage.RECORD_FAILED -> R.string.event_record_failed
                EventMessage.PLAY_FAILED -> R.string.event_play_failed
            },
        )
    }
    LaunchedEffect(messageText) {
        if (messageText != null) {
            snackbar.showSnackbar(messageText)
            onMessageShown()
        }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (form.isNew) R.string.new_event else R.string.edit_event)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_close), stringResource(R.string.cancel)) }
                },
                actions = {
                    TextButton(onClick = onSave, enabled = state.canSave, modifier = Modifier.testTag("saveEvent")) {
                        Text(stringResource(R.string.save), fontWeight = FontWeight.SemiBold)
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            TextField(
                value = form.title,
                onValueChange = onTitleChange,
                label = { Text(stringResource(R.string.event_title_optional)) },
                singleLine = true,
                shape = RectangleShape,
                colors = lineFieldColors(),
                modifier = Modifier.fillMaxWidth().testTag("eventTitle"),
            )
            DayField(form.day, state.isToday, onOpen = { picking = true })
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().testTag("noteMode")) {
                NoteMode.entries.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = form.mode == mode,
                        onClick = { onModeChange(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index, NoteMode.entries.size),
                        icon = {
                            Icon(
                                painterResource(if (mode == NoteMode.TEXT) R.drawable.ic_notes else R.drawable.ic_mic),
                                null,
                                Modifier.size(16.dp),
                            )
                        },
                        modifier = Modifier.testTag("mode-${mode.name.lowercase()}"),
                    ) { Text(stringResource(if (mode == NoteMode.TEXT) R.string.event_mode_text else R.string.event_mode_voice)) }
                }
            }
            if (form.mode == NoteMode.TEXT) {
                NoteField(form.note, state.overBy, onNoteChange)
            } else {
                VoicePanel(form, onRecord, onStopRecording, onTogglePlay, onDeleteVoice)
            }
            PeopleField(state.chosen, onAdd = { choosingPeople = true }, onRemove = onTogglePerson)
            Spacer(Modifier.heightIn(min = 24.dp))
        }
    }

    if (picking) {
        val todayMillis = epochDayToPickerMillis(state.today)
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = epochDayToPickerMillis(form.day),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= todayMillis
            },
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    picking = false
                    pickerState.selectedDateMillis?.let { onDayChange(pickerMillisToEpochDay(it)) }
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            picking = false
                            onDayChange(state.today)
                        },
                        modifier = Modifier.testTag("pickToday"),
                    ) { Text(stringResource(R.string.event_today)) }
                    TextButton(onClick = { picking = false }) { Text(stringResource(R.string.cancel)) }
                }
            },
        ) { DatePicker(state = pickerState) }
    }

    if (choosingPeople) {
        ModalBottomSheet(onDismissRequest = { choosingPeople = false }) {
            PeoplePickerContent(state.choices, form.peopleIds.toSet(), onTogglePerson, onDone = { choosingPeople = false })
        }
    }
}

/** F38: today by default, with a "Today" tag; a tap opens the day picker. */
@Composable
private fun DayField(day: Long, isToday: Boolean, onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FieldLabel(R.string.event_day)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(onClickLabel = stringResource(R.string.event_change_day), onClick = onOpen)
                .testTag("eventDay"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(painterResource(R.drawable.ic_calendar), null, Modifier.size(20.dp))
            Text(dayLong(day), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).testTag("eventDayText"))
            if (isToday) {
                Text(
                    stringResource(R.string.event_today),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.primary,
                    modifier = Modifier
                        .border(1.dp, colors.primary, MaterialTheme.shapes.extraSmall)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .testTag("todayTag"),
                )
            }
            Text(stringResource(R.string.event_change_day), color = colors.primary, fontWeight = FontWeight.SemiBold)
        }
        Text(stringResource(R.string.event_day_hint), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
    }
}

/** F38: up to 400 characters. Over the limit the counter and the border turn red, a message says by how much, Save is off. */
@Composable
private fun NoteField(note: String, overBy: Int, onNoteChange: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val over = overBy > 0
    OutlinedTextField(
        value = note,
        onValueChange = onNoteChange,
        label = { Text(stringResource(R.string.event_note)) },
        isError = over,
        minLines = 5,
        modifier = Modifier.fillMaxWidth().testTag("eventNote"),
        supportingText = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (over) pluralStringResource(R.plurals.event_note_over, overBy, overBy) else stringResource(R.string.event_note_hint, EventRules.NOTE_MAX),
                    modifier = Modifier
                        .weight(1f)
                        .semantics { if (over) liveRegion = LiveRegionMode.Polite }
                        .testTag(if (over) "noteTooLong" else "noteHint"),
                )
                Text(
                    stringResource(R.string.event_note_counter, note.length, EventRules.NOTE_MAX),
                    color = if (over) colors.error else colors.onSurfaceVariant,
                    fontWeight = if (over) FontWeight.SemiBold else FontWeight.Normal,
                    textAlign = TextAlign.End,
                    modifier = Modifier.testTag("noteCounter"),
                )
            }
        },
    )
}

/** F39: record (up to two minutes), stop, play, record again, delete. */
@Composable
private fun VoicePanel(
    form: EventForm,
    onRecord: () -> Unit,
    onStop: () -> Unit,
    onTogglePlay: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val max = EventRules.duration(EventRules.VOICE_MAX_MILLIS)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, colors.outline, MaterialTheme.shapes.medium)
            .background(colors.surfaceContainerLow, MaterialTheme.shapes.medium)
            .padding(16.dp)
            .testTag("voicePanel"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        when {
            form.recording -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(8.dp).background(colors.error, CircleShape))
                    Text(stringResource(R.string.event_recording), color = colors.error, fontWeight = FontWeight.SemiBold)
                }
                Text(
                    stringResource(R.string.event_voice_elapsed, EventRules.duration(form.elapsedMillis), max),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.testTag("recordTime"),
                )
                LinearProgressIndicator(
                    progress = { form.elapsedMillis.toFloat() / EventRules.VOICE_MAX_MILLIS },
                    modifier = Modifier.fillMaxWidth(),
                    drawStopIndicator = {},
                )
                OutlinedButton(
                    onClick = onStop,
                    border = BorderStroke(2.dp, colors.error),
                    shape = CircleShape,
                    modifier = Modifier.size(72.dp).testTag("stopRecording"),
                ) { Box(Modifier.size(22.dp).background(colors.error, MaterialTheme.shapes.extraSmall)) }
            }
            form.voiceFile != null -> {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PlayButton(form.playing, onTogglePlay)
                    Text(stringResource(R.string.event_voice_note), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text(EventRules.duration(form.voiceMillis ?: 0L), color = colors.onSurfaceVariant, modifier = Modifier.testTag("voiceLength"))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onRecord, modifier = Modifier.testTag("recordAgain")) { Text(stringResource(R.string.event_record_again)) }
                    TextButton(onClick = onDelete, modifier = Modifier.testTag("deleteVoice")) {
                        Text(stringResource(R.string.event_delete_voice), color = colors.error)
                    }
                }
            }
            else -> {
                OutlinedButton(
                    onClick = onRecord,
                    shape = CircleShape,
                    modifier = Modifier.size(72.dp).testTag("record"),
                ) { Icon(painterResource(R.drawable.ic_mic), stringResource(R.string.event_record), Modifier.size(28.dp)) }
                Text(stringResource(R.string.event_record), fontWeight = FontWeight.SemiBold)
            }
        }
        Text(
            stringResource(R.string.event_voice_hint, max),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun PlayButton(playing: Boolean, onToggle: () -> Unit, size: Int = 48) {
    val colors = MaterialTheme.colorScheme
    IconButton(
        onClick = onToggle,
        modifier = Modifier.size(size.dp).background(colors.primary, CircleShape).testTag("playVoice"),
    ) {
        Icon(
            painterResource(if (playing) R.drawable.ic_stop else R.drawable.ic_play),
            stringResource(if (playing) R.string.event_stop else R.string.event_play),
            tint = colors.onPrimary,
        )
    }
}

/** F40: people are optional. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PeopleField(chosen: List<Person>, onAdd: () -> Unit, onRemove: (Long) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(R.string.event_people)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            chosen.forEach { person ->
                InputChip(
                    selected = false,
                    onClick = { onRemove(person.id) },
                    label = { Text(person.name) },
                    trailingIcon = {
                        Icon(
                            painterResource(R.drawable.ic_close),
                            stringResource(R.string.event_remove_person, person.name),
                            Modifier.size(18.dp),
                        )
                    },
                    modifier = Modifier.testTag("chosen-${person.id}"),
                )
            }
            OutlinedButton(onClick = onAdd, shape = MaterialTheme.shapes.small, modifier = Modifier.testTag("addPeople")) {
                Icon(painterResource(R.drawable.ic_add), null, Modifier.size(18.dp))
                Text(stringResource(R.string.event_add_people), Modifier.padding(start = 6.dp))
            }
        }
    }
}

/** The list in the bottom sheet. Public so tests can check it without the sheet. */
@Composable
fun PeoplePickerContent(choices: List<Person>, chosen: Set<Long>, onToggle: (Long) -> Unit, onDone: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.event_pick_people), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = onDone, modifier = Modifier.testTag("pickDone")) { Text(stringResource(R.string.done)) }
        }
        if (choices.isEmpty()) {
            Text(
                stringResource(R.string.event_no_people_to_pick),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(24.dp),
            )
        }
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
            items(choices, key = { it.id }) { person ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggle(person.id) }
                        .padding(horizontal = 12.dp)
                        .testTag("pick-${person.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = person.id in chosen, onCheckedChange = { onToggle(person.id) })
                    Text(person.name, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

@Composable
private fun FieldLabel(text: Int) {
    Text(
        stringResource(text).uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
