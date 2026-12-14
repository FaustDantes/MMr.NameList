package com.michalmarcin.namelist.ui.events

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.michalmarcin.namelist.R
import com.michalmarcin.namelist.data.repo.EventRules
import com.michalmarcin.namelist.ui.AppViewModelFactory
import com.michalmarcin.namelist.ui.components.topHairline

@Composable
fun EventDetailRoute(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onOpenPerson: (Long) -> Unit,
    viewModel: EventDetailViewModel = viewModel(factory = AppViewModelFactory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.isGone) { if (state.isGone) onBack() }
    EventDetailScreen(
        state = state,
        onBack = onBack,
        onEdit = onEdit,
        onDelete = viewModel::delete,
        onTogglePlay = viewModel::togglePlay,
        onOpenPerson = onOpenPerson,
        onPlayFailedShown = viewModel::onPlayFailedShown,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventDetailScreen(
    state: EventDetailUiState,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    onTogglePlay: () -> Unit = {},
    onOpenPerson: (Long) -> Unit = {},
    onPlayFailedShown: () -> Unit = {},
) {
    val item = state.item
    var confirmDelete by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val failedText = stringResource(R.string.event_play_failed)
    LaunchedEffect(state.playFailed) {
        if (state.playFailed) {
            snackbar.showSnackbar(failedText)
            onPlayFailedShown()
        }
    }
    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.back)) }
                },
                actions = {
                    if (item != null) {
                        IconButton(onClick = { onEdit(item.event.id) }, modifier = Modifier.testTag("editEvent")) {
                            Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.edit))
                        }
                        IconButton(onClick = { confirmDelete = true }, modifier = Modifier.testTag("deleteEvent")) {
                            Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.delete))
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (item == null) return@Scaffold
        val event = item.event
        val colors = MaterialTheme.colorScheme
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(dayLong(event.day), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.testTag("eventDate"))
                event.title?.let { Text(it, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.testTag("eventTitle")) }
            }
            Column(Modifier.fillMaxWidth().topHairline(colors.outlineVariant).padding(top = 16.dp)) {
                if (event.voiceFile != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PlayButton(state.playing, onTogglePlay, size = 52)
                        Text(stringResource(R.string.event_voice_note), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Text(EventRules.duration(event.voiceMillis ?: 0L), color = colors.onSurfaceVariant)
                    }
                } else {
                    Text(event.note.orEmpty(), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.testTag("eventNote"))
                }
            }
            if (item.people.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().topHairline(colors.outlineVariant).padding(top = 16.dp)) {
                    Text(
                        stringResource(R.string.event_people_count, item.people.size).uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    item.people.forEach { person ->
                        Text(
                            person.name,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .topHairline(colors.outlineVariant)
                                .clickable { onOpenPerson(person.id) }
                                .padding(vertical = 13.dp)
                                .testTag("eventPerson-${person.id}"),
                        )
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_event_title)) },
            text = { Text(stringResource(R.string.delete_event_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                    modifier = Modifier.testTag("confirmDeleteEvent"),
                ) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
