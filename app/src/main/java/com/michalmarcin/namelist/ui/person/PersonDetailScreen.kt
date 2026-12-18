package com.michalmarcin.namelist.ui.person

import java.time.YearMonth
import java.time.LocalDate
import com.michalmarcin.namelist.ui.events.monthTitle
import com.michalmarcin.namelist.ui.events.EventRow
import com.michalmarcin.namelist.data.repo.EventItem
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Button
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.platform.LocalContext
import com.michalmarcin.namelist.data.repo.AddResult
import com.michalmarcin.namelist.data.repo.RelationView
import com.michalmarcin.namelist.platform.Coordinates
import com.michalmarcin.namelist.ui.map.WorldMap
import com.michalmarcin.namelist.ui.map.toMarker
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.michalmarcin.namelist.R
import com.michalmarcin.namelist.ui.archive.ArchiveAge
import com.michalmarcin.namelist.ui.archive.text
import com.michalmarcin.namelist.data.db.Person
import com.michalmarcin.namelist.ui.AppViewModelFactory
import com.michalmarcin.namelist.ui.components.Avatar
import com.michalmarcin.namelist.ui.components.hasPhoto
import com.michalmarcin.namelist.ui.components.topHairline

@Composable
fun PersonDetailRoute(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onOpenPerson: (Long) -> Unit,
    onShowOnMap: (Long) -> Unit,
    onOpenEvent: (Long) -> Unit = {},
    onAddEvent: (Long) -> Unit = {},
    viewModel: PersonDetailViewModel = viewModel(factory = AppViewModelFactory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(state.isDeleted) { if (state.isDeleted) onBack() }
    PersonDetailScreen(
        state = state,
        onBack = onBack,
        onEdit = onEdit,
        onDelete = viewModel::delete,
        onOpenMap = { person -> openMap(context, person) },
        onOpenPerson = onOpenPerson,
        onShowOnMap = onShowOnMap,
        onOpenEvent = onOpenEvent,
        onAddEvent = onAddEvent,
        onAddRelationship = viewModel::addRelationship,
        onChangeRelationshipType = viewModel::changeRelationshipType,
        onRemoveRelationship = viewModel::removeRelationship,
        onMessageShown = viewModel::clearMessage,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonDetailScreen(
    state: PersonDetailUiState,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenMap: (Person) -> Unit = {},
    onOpenPerson: (Long) -> Unit = {},
    onShowOnMap: (Long) -> Unit = {},
    onOpenEvent: (Long) -> Unit = {},
    onAddEvent: (Long) -> Unit = {},
    onAddRelationship: (Long, Long) -> Unit = { _, _ -> },
    onChangeRelationshipType: (Long, Long) -> Unit = { _, _ -> },
    onRemoveRelationship: (Long) -> Unit = {},
    onMessageShown: () -> Unit = {},
) {
    val person = state.person
    var confirmDelete by remember { mutableStateOf(false) }
    var addingRelation by rememberSaveable { mutableStateOf(false) }
    var changing by remember { mutableStateOf<RelationView?>(null) }
    var profileTab by rememberSaveable { mutableStateOf(ProfileTab.DETAILS) }
    val snackbar = remember { SnackbarHostState() }
    val duplicateText = stringResource(R.string.relationship_exists)
    LaunchedEffect(state.relationMessage) {
        if (state.relationMessage == AddResult.DUPLICATE) {
            snackbar.showSnackbar(duplicateText)
            onMessageShown()
        }
    }
    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.back))
                    }
                },
                actions = {
                    if (person != null) {
                        // F41: a new event with this person already added. Not for "Me".
                        if (!person.isSelf) {
                            IconButton(onClick = { onAddEvent(person.id) }, modifier = Modifier.testTag("addEventForPerson")) {
                                Icon(painterResource(R.drawable.ic_event_add), stringResource(R.string.add_event_with, firstName(person.name)))
                            }
                        }
                        IconButton(onClick = { onEdit(person.id) }, modifier = Modifier.testTag("edit")) {
                            Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.edit))
                        }
                        if (!person.isSelf) {
                            IconButton(onClick = { confirmDelete = true }, modifier = Modifier.testTag("delete")) {
                                Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.delete))
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (person != null) {
            PersonDetailContent(
                person = person,
                tabName = state.tabNames.joinToString(", ").ifEmpty { null },
                onOpenMap = onOpenMap,
                onShowOnMap = onShowOnMap,
                modifier = Modifier.padding(padding),
                tab = if (person.isSelf) ProfileTab.DETAILS else profileTab,
                onTab = { profileTab = it },
                eventCount = state.events.size,
                events = { PersonEventsTab(person, state.events, onOpenEvent, onAddEvent) },
            ) {
                RelationshipsSection(
                    relations = state.relations,
                    onOpenPerson = onOpenPerson,
                    onAdd = { addingRelation = true },
                    onChangeType = { changing = it },
                    onRemove = { onRemoveRelationship(it.id) },
                )
            }
        }
    }

    if (addingRelation && person != null) {
        ModalBottomSheet(onDismissRequest = { addingRelation = false }) {
            AddRelationshipContent(
                personName = person.name,
                candidates = state.candidates,
                types = state.relationTypes,
                onAdd = { otherId, type ->
                    addingRelation = false
                    onAddRelationship(otherId, type)
                },
            )
        }
    }

    changing?.let { relation ->
        BasicAlertDialog(onDismissRequest = { changing = null }) {
            Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                ChangeTypeContent(
                    name = relation.other.name,
                    types = state.relationTypes,
                    current = relation.type,
                    onSelect = { type ->
                        changing = null
                        onChangeRelationshipType(relation.id, type.id)
                    },
                    onCancel = { changing = null },
                )
            }
        }
    }

    if (confirmDelete && person != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_title, person.name)) },
            text = { Text(stringResource(R.string.delete_body)) },
            confirmButton = {
                TextButton(
                    shape = MaterialTheme.shapes.large,
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                    modifier = Modifier.testTag("confirmDelete"),
                ) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(shape = MaterialTheme.shapes.large, onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun PersonDetailContent(
    person: Person,
    tabName: String?,
    onOpenMap: (Person) -> Unit,
    onShowOnMap: (Long) -> Unit,
    modifier: Modifier = Modifier,
    tab: ProfileTab = ProfileTab.DETAILS,
    onTab: (ProfileTab) -> Unit = {},
    eventCount: Int = 0,
    events: @Composable () -> Unit = {},
    relationships: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        // Line design (ADR-038): the photo only when there is one, the name beside it, left aligned.
        Row(verticalAlignment = Alignment.Bottom) {
            if (hasPhoto(person.photoFile)) {
                Avatar(photoFile = person.photoFile, size = 104.dp)
                Spacer(Modifier.width(16.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(text = person.name, style = MaterialTheme.typography.headlineMedium)
                if (tabName != null) {
                    Text(
                        text = tabName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("tabLabel"),
                    )
                }
            }
        }
        // F41: Details and Events tabs. "Me" has no Events tab.
        if (!person.isSelf) {
            Spacer(Modifier.height(16.dp))
            ProfileTabs(tab, eventCount, onTab)
        }
        if (tab == ProfileTab.EVENTS) {
            events()
            Spacer(Modifier.height(24.dp))
            return@Column
        }
        person.askAbout?.let { ask ->
            // F23: what to ask next time, right below the name, under a line in the accent color.
            Spacer(Modifier.height(20.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .topHairline(MaterialTheme.colorScheme.primary)
                    .padding(vertical = 14.dp)
                    .testTag("askAboutBlock"),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    stringResource(R.string.ask_about),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(ask, style = MaterialTheme.typography.titleMedium)
            }
        }
        Spacer(Modifier.height(24.dp))
        // People saved before 1.1 have no stored date; they count from the day they were added.
        (person.firstMetOn ?: person.createdAt.takeIf { it > 0 }?.let { it / 86_400_000L })?.let { day ->
            Text(
                text = stringResource(R.string.first_met_on, formatEpochDay(day)),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.testTag("firstMetLabel"),
            )
            Spacer(Modifier.height(16.dp))
        }
        person.archivedAt?.let { archivedAt ->
            Text(
                text = stringResource(
                    R.string.archive_status,
                    formatEpochDay(millisToEpochDay(archivedAt)),
                    ArchiveAge.of(archivedAt, System.currentTimeMillis()).text(),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("archiveStatus"),
            )
            Spacer(Modifier.height(16.dp))
        }
        val facts = listOfNotNull(
            person.birthDate?.let { R.string.birth_date to formatEpochDay(it) },
            person.nativeLanguage?.let { R.string.native_language to it },
            person.education?.let { R.string.education to it },
            person.currentWork?.let { R.string.current_work to it },
        )
        if (facts.isNotEmpty()) {
            DetailSection(title = stringResource(R.string.more_details), modifier = Modifier.testTag("factsSection")) {
                facts.forEach { (label, value) ->
                    Column {
                        Text(
                            stringResource(label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(value, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        val coordinates = person.coordinates()
        if (person.metCity != null || coordinates != null) {
            DetailSection(title = stringResource(R.string.where_met), modifier = Modifier.testTag("placeSection")) {
                person.metCity?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
                if (coordinates != null) {
                    person.toMarker()?.let { marker ->
                        // Small map at the person's place; tap opens the full map there (M9).
                        WorldMap(
                            markers = listOf(marker),
                            focus = marker,
                            focusZoom = 5f,
                            interactive = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { onShowOnMap(person.id) }
                                .testTag("miniMap"),
                        )
                    }
                    Text(
                        text = stringResource(R.string.gps_coordinates, coordinates.format()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(
                        shape = MaterialTheme.shapes.large,
                        onClick = { onOpenMap(person) },
                        modifier = Modifier.testTag("openMap"),
                    ) {
                        Icon(painterResource(R.drawable.ic_place), contentDescription = null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.open_in_maps))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        relationships()
        Spacer(Modifier.height(12.dp))
        DetailSection(title = stringResource(R.string.notes)) {
            Text(
                text = person.notes.ifBlank { stringResource(R.string.no_notes) },
                style = MaterialTheme.typography.bodyLarge,
                color = if (person.notes.isBlank()) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
        }
        // F19: the time of the last save; people from before 1.1 show the day they were added.
        (person.lastUpdatedAt ?: person.createdAt.takeIf { it > 0 })?.let { millis ->
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.last_updated, formatDateTime(millis)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("lastUpdated"),
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

enum class ProfileTab { DETAILS, EVENTS }

private fun firstName(name: String) = name.trim().substringBefore(' ')

/** F41: "Details" and "Events 3" under the name, text tabs like People and Events (ADR-044). */
@Composable
private fun ProfileTabs(selected: ProfileTab, eventCount: Int, onSelect: (ProfileTab) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup()
            .drawBehind { drawLine(colors.outlineVariant, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
            .testTag("profileTabs"),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        ProfileTab.entries.forEach { tab ->
            val isSelected = tab == selected
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .selectable(selected = isSelected, onClick = { onSelect(tab) }, role = Role.Tab)
                    .drawBehind {
                        if (isSelected) {
                            val line = 2.dp.toPx()
                            drawRect(colors.primary, topLeft = Offset(0f, size.height - line), size = Size(size.width, line))
                        }
                    }
                    .testTag("profileTab-${tab.name.lowercase()}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    stringResource(if (tab == ProfileTab.DETAILS) R.string.profile_tab_details else R.string.profile_tab_events),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) colors.onSurface else colors.onSurfaceVariant,
                )
                if (tab == ProfileTab.EVENTS) {
                    Text(
                        eventCount.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.testTag("profileEventCount"),
                    )
                }
            }
        }
    }
}

/** F41: this person's events, newest first, by month; the add button on top. */
@Composable
private fun PersonEventsTab(person: Person, events: List<EventItem>, onOpenEvent: (Long) -> Unit, onAddEvent: (Long) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val name = firstName(person.name)
    Column(Modifier.fillMaxWidth().padding(top = 16.dp).testTag("personEvents")) {
        if (events.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().padding(vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(painterResource(R.drawable.ic_calendar), null, tint = colors.onSurfaceVariant, modifier = Modifier.size(40.dp))
                Text(
                    stringResource(R.string.person_no_events_title, name),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("personNoEvents"),
                )
                Text(
                    stringResource(R.string.person_no_events_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Button(onClick = { onAddEvent(person.id) }, shape = MaterialTheme.shapes.large, modifier = Modifier.testTag("addPersonEvent")) {
                    Icon(painterResource(R.drawable.ic_add), null, Modifier.size(18.dp))
                    Text(stringResource(R.string.add_event_with, name), Modifier.padding(start = 8.dp))
                }
            }
            return@Column
        }
        OutlinedButton(
            onClick = { onAddEvent(person.id) },
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("addPersonEvent"),
        ) {
            Icon(painterResource(R.drawable.ic_add), null, Modifier.size(18.dp))
            Text(stringResource(R.string.add_event_with, name), Modifier.padding(start = 8.dp).weight(1f))
        }
        var month: String? = null
        events.forEach { item ->
            val title = monthTitle(YearMonth.from(LocalDate.ofEpochDay(item.event.day)))
            if (title != month) {
                month = title
                Text(
                    title.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(top = 16.dp, bottom = 6.dp),
                )
            }
            EventRow(item, onOpenEvent)
        }
    }
}

/** A titled block under a thin line (Line design, ADR-038). Used on the detail screen and in Settings. */
@Composable
fun DetailSection(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .topHairline(MaterialTheme.colorScheme.outlineVariant)
            .padding(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        content()
    }
}

private fun Person.coordinates(): Coordinates? {
    val lat = metLat
    val lon = metLon
    return if (lat != null && lon != null) Coordinates(lat, lon) else null
}

/** Opens the user's map app at the saved point. The map app, not this app, decides what goes online. */
private fun openMap(context: Context, person: Person) {
    val coordinates = person.coordinates() ?: return
    val point = coordinates.format().replace(" ", "")
    val uri = Uri.parse("geo:$point?q=$point(${Uri.encode(person.name)})")
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, R.string.no_map_app, Toast.LENGTH_SHORT).show()
    }
}
