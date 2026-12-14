package com.michalmarcin.namelist.ui.events

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.michalmarcin.namelist.R
import com.michalmarcin.namelist.data.repo.EventItem
import com.michalmarcin.namelist.data.repo.EventRules
import com.michalmarcin.namelist.platform.EventsView
import com.michalmarcin.namelist.ui.AppViewModelFactory
import com.michalmarcin.namelist.ui.components.EmptyState
import com.michalmarcin.namelist.ui.components.Section
import com.michalmarcin.namelist.ui.components.SectionTabs
import com.michalmarcin.namelist.ui.components.topHairline
import com.michalmarcin.namelist.ui.people.AddButtonSize
import com.michalmarcin.namelist.ui.people.SearchField

@Composable
fun EventsRoute(
    onPeople: () -> Unit,
    onSettings: () -> Unit,
    onAddEvent: () -> Unit,
    onOpenEvent: (Long) -> Unit,
    viewModel: EventsViewModel = viewModel(factory = AppViewModelFactory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    EventsScreen(
        state = state,
        onPeople = onPeople,
        onSettings = onSettings,
        onAddEvent = onAddEvent,
        onOpenEvent = onOpenEvent,
        onQueryChange = viewModel::onQueryChange,
        onViewChange = viewModel::onViewChange,
        onPreviousMonth = viewModel::onPreviousMonth,
        onNextMonth = viewModel::onNextMonth,
        onSelectDay = viewModel::onSelectDay,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventsScreen(
    state: EventsUiState,
    onAddEvent: () -> Unit,
    onOpenEvent: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onPeople: () -> Unit = {},
    onSettings: () -> Unit = {},
    onQueryChange: (String) -> Unit = {},
    onViewChange: (EventsView) -> Unit = {},
    onPreviousMonth: () -> Unit = {},
    onNextMonth: () -> Unit = {},
    onSelectDay: (Long) -> Unit = {},
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.events_title)) },
                actions = {
                    IconButton(onClick = onSettings, modifier = Modifier.testTag("settings")) {
                        Icon(painterResource(R.drawable.ic_settings), contentDescription = stringResource(R.string.settings))
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddEvent,
                modifier = Modifier.size(AddButtonSize).testTag("addEvent"),
                shape = MaterialTheme.shapes.large,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
            ) {
                Icon(painterResource(R.drawable.ic_add), stringResource(R.string.add_event), Modifier.size(28.dp))
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            SectionTabs(
                selected = Section.EVENTS,
                onSelect = { if (it == Section.PEOPLE) onPeople() },
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            ViewLine(state.total, state.view, onViewChange, Modifier.padding(horizontal = 24.dp))
            SearchField(
                query = state.query,
                onQueryChange = onQueryChange,
                placeholder = R.string.search_events,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            when {
                state.isLoading -> Unit
                state.showEmpty -> EmptyState(
                    icon = R.drawable.ic_calendar,
                    title = stringResource(R.string.events_empty_title),
                    body = stringResource(R.string.events_empty_body),
                    modifier = Modifier.weight(1f).fillMaxWidth().testTag("eventsEmpty"),
                )
                state.showNoMatches -> EmptyState(
                    icon = R.drawable.ic_search,
                    title = stringResource(R.string.no_matches_title),
                    body = stringResource(R.string.events_no_matches_body, state.query.trim()),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
                state.view == EventsView.LIST -> EventList(state.groups, onOpenEvent, Modifier.weight(1f))
                else -> CalendarView(state, onPreviousMonth, onNextMonth, onSelectDay, onOpenEvent, Modifier.weight(1f))
            }
        }
    }
}

/** "5 events · List": the count and the view switch, like the sort line of People (ADR-039). */
@Composable
private fun ViewLine(count: Int, view: EventsView, onViewChange: (EventsView) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            pluralStringResource(R.plurals.events_count, count, count),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            modifier = Modifier.testTag("eventsCount"),
        )
        Text(" · ", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        Box {
            val viewLabel = stringResource(R.string.events_view)
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clickable(onClickLabel = viewLabel) { open = true }
                    .testTag("viewMenu"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(view.label()), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Icon(painterResource(R.drawable.ic_expand_more), null, tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                EventsView.entries.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(stringResource(option.label())) },
                        trailingIcon = { if (option == view) Icon(painterResource(R.drawable.ic_check), null) },
                        onClick = {
                            open = false
                            onViewChange(option)
                        },
                        modifier = Modifier.testTag("view-${option.name.lowercase()}"),
                    )
                }
            }
        }
    }
}

private fun EventsView.label() = if (this == EventsView.LIST) R.string.events_view_list else R.string.events_view_calendar

@Composable
private fun EventList(groups: List<MonthGroup>, onOpenEvent: (Long) -> Unit, modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier.fillMaxWidth().testTag("eventList"),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 104.dp),
    ) {
        groups.forEach { group ->
            item(key = "month-${group.title}") { MonthLabel(group.title) }
            items(group.items, key = { it.event.id }) { item -> EventRow(item, onOpenEvent) }
        }
    }
}

@Composable
private fun MonthLabel(title: String) {
    Text(
        title.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 16.dp, bottom = 6.dp),
    )
}

/** One event: the day, the headline, the note or the voice note, and the people (F37). */
@Composable
internal fun EventRow(item: EventItem, onOpenEvent: (Long) -> Unit, showDay: Boolean = true) {
    val event = item.event
    val colors = MaterialTheme.colorScheme
    val voice = event.voiceFile != null
    val headline = EventRules.headline(event) ?: stringResource(R.string.event_voice_note)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .topHairline(colors.outlineVariant)
            .clickable { onOpenEvent(event.id) }
            .padding(vertical = 12.dp)
            .testTag("event-${event.id}"),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (showDay) {
            Column(Modifier.width(36.dp)) {
                Text(
                    java.time.LocalDate.ofEpochDay(event.day).dayOfMonth.toString().padStart(2, '0'),
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(weekdayShort(event.day), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(headline, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            when {
                voice -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(painterResource(R.drawable.ic_mic), null, tint = colors.primary, modifier = Modifier.size(14.dp))
                    Text(
                        stringResource(R.string.event_voice_with_length, EventRules.duration(event.voiceMillis ?: 0L)),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.primary,
                    )
                }
                event.title != null && event.note != null -> Text(
                    event.note,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (item.people.isNotEmpty()) {
                val shown = item.people.take(2).joinToString(", ") { it.name.substringBefore(' ') }
                val more = item.people.size - 2
                Text(
                    if (more > 0) stringResource(R.string.event_people_more, shown, more) else shown,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CalendarView(
    state: EventsUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDay: (Long) -> Unit,
    onOpenEvent: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val month = state.calendar ?: return
    val colors = MaterialTheme.colorScheme
    LazyColumn(
        modifier = modifier.fillMaxWidth().testTag("calendar"),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 104.dp),
    ) {
        item(key = "header") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(month.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).testTag("calendarTitle"))
                IconButton(onClick = onPreviousMonth, modifier = Modifier.testTag("previousMonth")) {
                    Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.calendar_previous))
                }
                IconButton(onClick = onNextMonth, enabled = state.canGoNext, modifier = Modifier.testTag("nextMonth")) {
                    Icon(painterResource(R.drawable.ic_chevron_right), stringResource(R.string.calendar_next))
                }
            }
        }
        item(key = "grid") {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    month.weekdays.forEach {
                        Text(
                            it,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                val cells: List<Int?> = List(month.leadingBlanks) { null } + (1..month.days).toList()
                cells.chunked(7).forEach { week ->
                    Row(Modifier.fillMaxWidth()) {
                        week.forEach { day ->
                            Box(Modifier.weight(1f).height(44.dp), contentAlignment = Alignment.Center) {
                                if (day != null) DayCell(month, day, state.selectedDay, onSelectDay)
                            }
                        }
                        repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        item(key = "dayLabel") {
            Text(
                dayLong(state.selectedDay),
                style = MaterialTheme.typography.labelLarge,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(top = 16.dp, bottom = 6.dp).testTag("selectedDay"),
            )
        }
        if (state.dayItems.isEmpty()) {
            item(key = "noEvents") {
                Text(
                    stringResource(R.string.events_none_on_day),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
        }
        items(state.dayItems, key = { it.event.id }) { EventRow(it, onOpenEvent, showDay = false) }
    }
}

@Composable
private fun DayCell(month: CalendarMonth, day: Int, selectedDay: Long, onSelectDay: (Long) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val epochDay = month.epochDay(day)
    val selected = epochDay == selectedDay
    val hasEvent = day in month.eventDays
    val isToday = day == month.today
    val future = month.today != null && day > month.today
    val label = dayLong(epochDay)
    val withEvents = if (hasEvent) stringResource(R.string.calendar_day_has_events) else ""
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(MaterialTheme.shapes.small)
            .then(if (selected) Modifier.background(colors.onSurface) else Modifier)
            .then(if (isToday && !selected) Modifier.border(1.dp, colors.onSurface, MaterialTheme.shapes.small) else Modifier)
            .clickable { onSelectDay(epochDay) }
            .semantics {
                this.selected = selected
                contentDescription = "$label$withEvents"
            }
            .testTag("day-$day"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            day.toString(),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = when {
                selected -> colors.surface
                future -> colors.onSurfaceVariant
                else -> colors.onSurface
            },
        )
        if (hasEvent) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 5.dp)
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(if (selected) colors.surface else colors.primary)
                    .testTag("dot-$day"),
            )
        }
    }
}
