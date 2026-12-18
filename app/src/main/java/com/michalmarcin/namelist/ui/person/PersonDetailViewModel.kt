package com.michalmarcin.namelist.ui.person

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.michalmarcin.namelist.data.db.Person
import com.michalmarcin.namelist.data.db.RelationKind
import com.michalmarcin.namelist.data.repo.AddResult
import com.michalmarcin.namelist.data.repo.PeopleRepository
import com.michalmarcin.namelist.data.repo.RelationTypesRepository
import com.michalmarcin.namelist.data.repo.RelationView
import com.michalmarcin.namelist.data.repo.RelationshipsRepository
import com.michalmarcin.namelist.data.repo.TabsRepository
import com.michalmarcin.namelist.ui.nav.PersonRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import com.michalmarcin.namelist.data.repo.EventItem
import com.michalmarcin.namelist.data.repo.EventsRepository
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PersonDetailUiState(
    val person: Person? = null,
    /** Names of all tabs of the person (F28). */
    val tabNames: List<String> = emptyList(),
    val relations: List<RelationView> = emptyList(),
    /** All relationship types, in the order of Settings (F30). */
    val relationTypes: List<RelationKind> = emptyList(),
    /** People this person can be linked to: everyone else, "Me" first. */
    val candidates: List<Person> = emptyList(),
    val relationMessage: AddResult? = null,
    /** F41: the events this person was at, the newest first; [EventItem.people] holds only the others. */
    val events: List<EventItem> = emptyList(),
    val isLoading: Boolean = true,
    val isDeleted: Boolean = false,
)

class PersonDetailViewModel(
    private val repository: PeopleRepository,
    tabs: TabsRepository,
    private val relationships: RelationshipsRepository,
    relationTypes: RelationTypesRepository,
    handle: SavedStateHandle,
    events: EventsRepository? = null,
) : ViewModel() {

    private val id = handle.toRoute<PersonRoute>().id
    private val deleted = MutableStateFlow(false)
    private val message = MutableStateFlow<AddResult?>(null)

    private val base = combine(
        repository.observePerson(id),
        tabs.observeTabs(),
        repository.observeTabIds(id),
        relationTypes.observeTypes(),
        deleted,
    ) { person, tabList, tabIds, types, isDeleted ->
        PersonDetailUiState(
            person = person,
            tabNames = tabList.filter { it.id in tabIds }.map { it.name },
            relationTypes = types,
            isLoading = false,
            isDeleted = isDeleted || person == null,
        )
    }

    private val personEvents = events?.observeItemsForPerson(id) ?: flowOf(emptyList())

    val uiState: StateFlow<PersonDetailUiState> =
        combine(base, relationships.observeFor(id), repository.observeEveryone(), message, personEvents) { state, relations, everyone, msg, list ->
            state.copy(relations = relations, candidates = everyone.filter { it.id != id }, relationMessage = msg, events = list)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PersonDetailUiState())

    fun addRelationship(otherId: Long, typeId: Long) {
        viewModelScope.launch {
            val result = relationships.add(id, otherId, typeId)
            message.value = result.takeIf { it != AddResult.ADDED }
        }
    }

    fun changeRelationshipType(relationId: Long, typeId: Long) {
        viewModelScope.launch { relationships.changeType(relationId, viewerId = id, typeId = typeId) }
    }

    fun removeRelationship(relationId: Long) {
        viewModelScope.launch { relationships.delete(relationId) }
    }

    fun clearMessage() {
        message.value = null
    }

    fun delete() {
        viewModelScope.launch {
            repository.delete(id)
            deleted.value = true
        }
    }
}
