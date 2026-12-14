package com.michalmarcin.namelist.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * One note for a day or an event (F36, ADR-043). [day] is the calendar day as an epoch day.
 * An event has either a text [note] or a voice note ([voiceFile] in the voice folder, [voiceMillis] long), never both.
 * [title] is optional.
 */
@Entity(tableName = "event", indices = [Index("day")])
data class Event(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Long,
    val title: String? = null,
    val note: String? = null,
    val voiceFile: String? = null,
    val voiceMillis: Long? = null,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

/** The people at an event (F40). Deleting the event or the person removes the link. */
@Entity(
    tableName = "event_person",
    primaryKeys = ["eventId", "personId"],
    foreignKeys = [
        ForeignKey(entity = Event::class, parentColumns = ["id"], childColumns = ["eventId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Person::class, parentColumns = ["id"], childColumns = ["personId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("personId")],
)
data class EventPerson(val eventId: Long, val personId: Long)

@Dao
interface EventDao {
    /** The newest day first; on one day, the newest note first. */
    @Query("SELECT * FROM event ORDER BY day DESC, createdAt DESC, id DESC")
    fun observeAll(): Flow<List<Event>>

    @Query("SELECT * FROM event_person")
    fun observeLinks(): Flow<List<EventPerson>>

    @Query(
        "SELECT e.* FROM event e JOIN event_person l ON l.eventId = e.id WHERE l.personId = :personId " +
            "ORDER BY e.day DESC, e.createdAt DESC, e.id DESC",
    )
    fun observeForPerson(personId: Long): Flow<List<Event>>

    @Query("SELECT * FROM event WHERE id = :id")
    suspend fun get(id: Long): Event?

    @Query("SELECT personId FROM event_person WHERE eventId = :id")
    suspend fun peopleOf(id: Long): List<Long>

    @Insert
    suspend fun insert(event: Event): Long

    @Update
    suspend fun update(event: Event)

    @Query("DELETE FROM event WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM event_person WHERE eventId = :id")
    suspend fun clearPeople(id: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLinks(links: List<EventPerson>)

    @Transaction
    suspend fun setPeople(id: Long, people: Collection<Long>) {
        clearPeople(id)
        insertLinks(people.distinct().map { EventPerson(id, it) })
    }

    @Query("SELECT * FROM event ORDER BY id")
    suspend fun getAll(): List<Event>

    @Query("SELECT * FROM event_person")
    suspend fun getAllLinks(): List<EventPerson>

    @Insert
    suspend fun insertAll(events: List<Event>)

    @Query("DELETE FROM event")
    suspend fun deleteAll()
}
