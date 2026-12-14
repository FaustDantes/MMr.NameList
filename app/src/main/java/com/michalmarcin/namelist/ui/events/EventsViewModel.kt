package com.michalmarcin.namelist.ui.events

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.michalmarcin.namelist.data.repo.EventItem
import com.michalmarcin.namelist.data.repo.EventRules
import com.michalmarcin.namelist.data.repo.EventsRepository
import com.michalmarcin.namelist.platform.EventsView
import com.michalmarcin.namelist.platform.SettingsStore
import com.michalmarcin.namelist.ui.person.formatEpochDay
import com.michalmarcin.namelist.ui.person.todayEpochDay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.YearMonth

/** The events of one month in the list view. */
data class MonthGroup(val title: String, val items: List<EventItem>)

data class EventsUiState(
    val query: String = "",
    val view: EventsView = EventsView.LIST,
    /** The events that match the search, the newest first. */
    val items: List<EventItem> = emptyList(),
    val groups: List<MonthGroup> = emptyList(),
    val calendar: CalendarMonth? = null,
    val selectedDay: Long = 0,
    val dayItems: List<EventItem> = emptyList(),
    /** No month after the current one: events are about days that happened. */
    val canGoNext: Boolean = false,
    val total: Int = 0,
    val isLoading: Boolean = true,
) {
    val showEmpty: Boolean get() = !isLoading && total == 0
    val showNoMatches: Boolean get() = !isLoading && total > 0 && items.isEmpty() && query.isNotBlank()
}

/** The Events tab (F37): a list by month or a calendar, with search. */
class EventsViewModel(
    repository: EventsRepository,
    private val settings: SettingsStore? = null,
    private val today: () -> Long = ::todayEpochDay,
    private val dayLabel: (Long) -> String = { formatEpochDay(it) },
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val view = MutableStateFlow(settings?.eventsView?.value ?: EventsView.LIST)
    private val month = MutableStateFlow(YearMonth.from(LocalDate.ofEpochDay(today())))
    private val selectedDay = MutableStateFlow(today())

    val uiState: StateFlow<EventsUiState> =
        combine(repository.observeItems(), query, view, month, selectedDay) { all, q, v, m, day ->
            val items = all.filter { EventRules.matches(it, q, dayLabel) }
            EventsUiState(
                query = q,
                view = v,
                items = items,
                groups = items.groupBy { YearMonth.from(LocalDate.ofEpochDay(it.event.day)) }
                    .map { (ym, list) -> MonthGroup(monthTitle(ym), list) },
                calendar = calendarMonth(m, items.map { it.event.day }, today()),
                selectedDay = day,
                dayItems = items.filter { it.event.day == day },
                canGoNext = m < YearMonth.from(LocalDate.ofEpochDay(today())),
                total = all.size,
                isLoading = false,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EventsUiState())

    fun onQueryChange(value: String) {
        query.value = value
    }

    fun onViewChange(value: EventsView) {
        view.value = value
        settings?.setEventsView(value)
    }

    fun onPreviousMonth() {
        month.value = month.value.minusMonths(1)
    }

    fun onNextMonth() {
        if (month.value < YearMonth.from(LocalDate.ofEpochDay(today()))) month.value = month.value.plusMonths(1)
    }

    fun onSelectDay(epochDay: Long) {
        selectedDay.value = epochDay
    }
}
