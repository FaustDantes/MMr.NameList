package com.michalmarcin.namelist.data

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.michalmarcin.namelist.data.db.AppDatabase
import com.michalmarcin.namelist.data.db.Event
import com.michalmarcin.namelist.data.db.Person
import com.michalmarcin.namelist.data.repo.EventDraft
import com.michalmarcin.namelist.data.repo.EventItem
import com.michalmarcin.namelist.data.repo.EventRules
import com.michalmarcin.namelist.data.repo.EventsRepository
import com.michalmarcin.namelist.data.repo.NoteMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** F36 to F40: events, their rules and their people. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class EventsTest {

    private val db = AppDatabase.build(ApplicationProvider.getApplicationContext(), inMemory = true)
    private val deletedVoices = mutableListOf<String?>()
    private var now = 1_000L
    private val repo = EventsRepository(db.eventDao(), db.personDao(), deleteVoice = { deletedVoices += it }, clock = { now })

    @After
    fun close() = db.close()

    private fun person(name: String) = runBlocking { db.personDao().insert(Person(name = name, sortIndex = 1)) }

    @Test
    fun theNoteLimitIs400Characters() {
        assertEquals(0, EventRules.overBy("a".repeat(400)))
        assertEquals(12, EventRules.overBy("a".repeat(412)))
        assertTrue(EventRules.canSave(NoteMode.TEXT, "a".repeat(400), null))
        assertFalse(EventRules.canSave(NoteMode.TEXT, "a".repeat(401), null))
        assertFalse(EventRules.canSave(NoteMode.TEXT, "   ", null))
        // A voice note does not need text; a voice event without a file cannot be saved.
        assertTrue(EventRules.canSave(NoteMode.VOICE, "", "a.m4a"))
        assertFalse(EventRules.canSave(NoteMode.VOICE, "some text", null))
    }

    @Test
    fun theHeadlineIsTheTitleElseTheFirstLineOfTheNote() {
        assertEquals("Market", EventRules.headline(Event(day = 1, title = " Market ", note = "x")))
        assertEquals("First line", EventRules.headline(Event(day = 1, note = "\n First line \nsecond")))
        assertNull(EventRules.headline(Event(day = 1, voiceFile = "a.m4a")))
        assertEquals("0:42", EventRules.duration(42_000))
        assertEquals("2:00", EventRules.duration(EventRules.VOICE_MAX_MILLIS))
    }

    @Test
    fun searchFindsTitleNotePeopleAndDay() {
        val item = EventItem(Event(day = 20_000, title = "Christmas market", note = "Mulled wine"), listOf(Person(id = 2, name = "Anna Nováková")))
        val label = { _: Long -> "13 Dec 2026" }
        assertTrue(EventRules.matches(item, "market", label))
        assertTrue(EventRules.matches(item, "WINE", label))
        assertTrue(EventRules.matches(item, "anna", label))
        assertTrue(EventRules.matches(item, "dec 2026", label))
        assertFalse(EventRules.matches(item, "badminton", label))
    }

    @Test
    fun aTextEventIsSavedWithItsPeopleAndTheTitleIsOptional() = runBlocking {
        val anna = person("Anna")
        val peter = person("Peter")
        val id = repo.save(EventDraft(day = 20_000, title = "  ", note = " Lunch ", peopleIds = listOf(peter, anna)))
        val item = repo.observeItems().first().single()
        assertEquals(id, item.event.id)
        assertNull(item.event.title)
        assertEquals("Lunch", item.event.note)
        assertEquals(listOf("Anna", "Peter"), item.people.map { it.name })
        assertEquals(1_000L, item.event.createdAt)
    }

    @Test(expected = IllegalArgumentException::class)
    fun anEventWithoutANoteIsRefused() {
        runBlocking { repo.save(EventDraft(day = 20_000, title = "Only a title")) }
    }

    @Test
    fun aVoiceNoteReplacesTheTextAndAReplacedFileIsDeleted() = runBlocking {
        val id = repo.save(EventDraft(day = 20_000, note = "text", voiceFile = "one.m4a", voiceMillis = 42_000))
        assertNull(repo.get(id)?.note)
        assertEquals(42_000L, repo.get(id)?.voiceMillis)
        now = 2_000L
        repo.save(EventDraft(id = id, day = 20_000, voiceFile = "two.m4a", voiceMillis = 10_000))
        assertEquals(listOf<String?>("one.m4a"), deletedVoices)
        // Back to text: the voice file goes too.
        repo.save(EventDraft(id = id, day = 20_001, note = "Back to text"))
        assertEquals(listOf<String?>("one.m4a", "two.m4a"), deletedVoices)
        val event = repo.get(id)!!
        assertEquals(1_000L, event.createdAt)
        assertEquals(2_000L, event.updatedAt)
        assertNull(event.voiceFile)
    }

    @Test
    fun deletingAPersonRemovesOnlyTheLinkAndDeletingTheEventRemovesItsVoice() = runBlocking {
        val anna = person("Anna")
        val id = repo.save(EventDraft(day = 20_000, voiceFile = "v.m4a", voiceMillis = 5_000, peopleIds = listOf(anna)))
        assertEquals(1, repo.observeForPerson(anna).first().size)
        db.personDao().deleteById(anna)
        assertTrue(repo.observeItems().first().single().people.isEmpty())
        repo.delete(id)
        assertTrue(repo.observeItems().first().isEmpty())
        assertEquals(listOf<String?>("v.m4a"), deletedVoices)
    }

    @Test
    fun aPersonsEventsListOnlyTheOtherPeople() = runBlocking {
        val anna = person("Anna")
        val peter = person("Peter")
        repo.save(EventDraft(day = 20_000, note = "with both", peopleIds = listOf(anna, peter)))
        repo.save(EventDraft(day = 20_001, note = "only Peter", peopleIds = listOf(peter)))
        val annas = repo.observeItemsForPerson(anna).first()
        assertEquals(listOf("with both"), annas.map { it.event.note })
        assertEquals(listOf("Peter"), annas.single().people.map { it.name })
        assertEquals(2, repo.observeItemsForPerson(peter).first().size)
    }

    @Test
    fun theNewestDayComesFirst() = runBlocking {
        repo.save(EventDraft(day = 19_000, note = "old"))
        repo.save(EventDraft(day = 21_000, note = "new"))
        repo.save(EventDraft(day = 20_000, note = "middle"))
        assertEquals(listOf("new", "middle", "old"), repo.observeItems().first().map { it.event.note })
    }
}
