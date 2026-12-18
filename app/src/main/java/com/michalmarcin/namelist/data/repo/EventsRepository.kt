package com.michalmarcin.namelist.data.repo

import com.michalmarcin.namelist.data.db.Event
import com.michalmarcin.namelist.data.db.EventDao
import com.michalmarcin.namelist.data.db.Person
import com.michalmarcin.namelist.data.db.PersonDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.util.Locale

/** An event with the people at it, sorted by name. */
data class EventItem(val event: Event, val people: List<Person>)

/** What the edit form saves. [id] = 0 makes a new event. */
data class EventDraft(
    val id: Long = 0,
    val day: Long,
    val title: String? = null,
    val note: String? = null,
    val voiceFile: String? = null,
    val voiceMillis: Long? = null,
    val peopleIds: Collection<Long> = emptyList(),
)

/** An event keeps a text note or a voice note (F38, F39). */
enum class NoteMode { TEXT, VOICE }

/** The rules of an event, in one place so the form, the repository and the tests agree (ADR-043). */
object EventRules {
    /** F38: a text note has at most this many characters. */
    const val NOTE_MAX = 400

    /** F39: a voice note is at most two minutes long. */
    const val VOICE_MAX_MILLIS = 120_000L

    /** How many characters the note has over the limit; 0 when it fits. */
    fun overBy(note: String): Int = (note.length - NOTE_MAX).coerceAtLeast(0)

    /** The title is optional (F36), so an event needs a note: text that fits, or a voice note. */
    fun canSave(mode: NoteMode, note: String, voiceFile: String?): Boolean = when (mode) {
        NoteMode.TEXT -> note.isNotBlank() && note.length <= NOTE_MAX
        NoteMode.VOICE -> voiceFile != null
    }

    /** The line that names an event in lists: the title, else the first line of the note; null for a voice note without a title. */
    fun headline(event: Event): String? =
        event.title?.trim()?.takeIf { it.isNotEmpty() }
            ?: event.note?.lineSequence()?.map { it.trim() }?.firstOrNull { it.isNotEmpty() }

    /** "0:42" */
    fun duration(millis: Long): String {
        val seconds = (millis + 500) / 1000
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
    }

    /** Search (F37): title, note, the names of the people and the day as the app shows it. Case is ignored. */
    fun matches(item: EventItem, query: String, dayLabel: (Long) -> String): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return true
        val e = item.event
        return listOfNotNull(e.title, e.note, dayLabel(e.day)).any { it.contains(q, ignoreCase = true) } ||
            item.people.any { it.name.contains(q, ignoreCase = true) }
    }
}

class EventsRepository(
    private val events: EventDao,
    private val people: PersonDao,
    private val deleteVoice: (String?) -> Unit = {},
    private val clock: () -> Long = System::currentTimeMillis,
) {

    fun observeItems(): Flow<List<EventItem>> =
        combine(events.observeAll(), events.observeLinks(), people.observeAll()) { list, links, everyone ->
            val byId = everyone.associateBy { it.id }
            val linked = links.groupBy({ it.eventId }, { it.personId })
            list.map { event ->
                EventItem(event, linked[event.id].orEmpty().mapNotNull(byId::get).sortedBy { it.name.lowercase() })
            }
        }

    fun observeItem(id: Long): Flow<EventItem?> = observeItems().map { items -> items.firstOrNull { it.event.id == id } }

    /** F41: the events of one person with the other people at them, the newest first. */
    fun observeItemsForPerson(personId: Long): Flow<List<EventItem>> = observeItems().map { items ->
        items.filter { item -> item.people.any { it.id == personId } }
            .map { item -> item.copy(people = item.people.filter { it.id != personId }) }
    }

    /** F40: the events of one person, the newest first. */
    fun observeForPerson(personId: Long): Flow<List<Event>> = events.observeForPerson(personId)

    /** People the user can add to an event: everyone but "Me" and the archive, A to Z. */
    fun observeChoices(): Flow<List<Person>> = people.observeOthers().map { list -> list.sortedBy { it.name.lowercase() } }

    /** Everyone, so an event still shows a person who is archived now. */
    fun observeEveryone(): Flow<List<Person>> = people.observeAll()

    suspend fun get(id: Long): Event? = events.get(id)

    suspend fun peopleOf(id: Long): List<Long> = events.peopleOf(id)

    /**
     * Saves the draft and returns the event's id. A draft keeps a text note or a voice note, not both.
     * A voice file the event does not use any more is deleted.
     */
    suspend fun save(draft: EventDraft): Long {
        val note = draft.note?.trim()?.takeIf { it.isNotEmpty() }
        val voice = draft.voiceFile
        require(voice != null || (note != null && note.length <= EventRules.NOTE_MAX)) { "An event needs a note" }
        val now = clock()
        val old = if (draft.id != 0L) events.get(draft.id) else null
        val event = Event(
            id = old?.id ?: 0L,
            day = draft.day,
            title = draft.title?.trim()?.takeIf { it.isNotEmpty() },
            note = if (voice != null) null else note,
            voiceFile = voice,
            voiceMillis = if (voice != null) draft.voiceMillis else null,
            createdAt = old?.createdAt ?: now,
            updatedAt = now,
        )
        val id = if (old == null) events.insert(event) else event.id.also { events.update(event) }
        events.setPeople(id, draft.peopleIds)
        if (old?.voiceFile != null && old.voiceFile != voice) deleteVoice(old.voiceFile)
        return id
    }

    suspend fun delete(id: Long) {
        val event = events.get(id) ?: return
        events.delete(id)
        deleteVoice(event.voiceFile)
    }
}
