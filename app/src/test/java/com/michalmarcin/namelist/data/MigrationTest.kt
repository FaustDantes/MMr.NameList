package com.michalmarcin.namelist.data

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.michalmarcin.namelist.data.db.AppDatabase
import com.michalmarcin.namelist.data.db.Migration6To7
import com.michalmarcin.namelist.data.db.PersonTabMigration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** N4: data survives app updates. Each schema version must migrate without loss. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class MigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        listOf(PersonTabMigration()),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test
    fun version1To2KeepsPeopleAndAddsTabs() {
        helper.createDatabase(DB, 1).apply {
            execSQL(
                "INSERT INTO person (id, name, notes, photoFile, isSelf, sortIndex, createdAt) VALUES " +
                    "(1, 'Me', '', NULL, 1, 0, 0), (2, 'Anna', 'met in Brno', 'a.jpg', 0, 1, 5)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(DB, 2, true)

        db.query("SELECT name, notes, photoFile, sortIndex, tabId FROM person WHERE id = 2").use {
            assertTrue(it.moveToFirst())
            assertEquals("Anna", it.getString(0))
            assertEquals("met in Brno", it.getString(1))
            assertEquals("a.jpg", it.getString(2))
            assertEquals(1L, it.getLong(3))
            assertTrue(it.isNull(4))
        }
        db.query("SELECT COUNT(*) FROM person").use {
            it.moveToFirst()
            assertEquals(2, it.getInt(0))
        }
        db.query("SELECT COUNT(*) FROM tab").use {
            it.moveToFirst()
            assertEquals(0, it.getInt(0))
        }
    }

    @Test
    fun version2To3AddsRelationships() {
        helper.createDatabase(DB, 2).apply {
            execSQL("INSERT INTO tab (id, name, sortIndex) VALUES (1, 'Work', 1)")
            execSQL(
                "INSERT INTO person (id, name, notes, isSelf, sortIndex, createdAt, tabId) VALUES " +
                    "(1, 'Me', '', 1, 0, 0, NULL), (2, 'Anna', '', 0, 1, 5, 1)",
            )
            close()
        }
        val db = helper.runMigrationsAndValidate(DB, 3, true)
        db.query("SELECT tabId FROM person WHERE id = 2").use {
            assertTrue(it.moveToFirst())
            assertEquals(1L, it.getLong(0))
        }
        db.execSQL("INSERT INTO relationship (fromPersonId, toPersonId, type) VALUES (2, 1, 'FRIEND')")
    }

    @Test
    fun version3To4AddsFirstMetDateAndKeepsPeople() {
        helper.createDatabase(DB, 3).apply {
            execSQL("INSERT INTO person (id, name, notes, isSelf, sortIndex, createdAt) VALUES (2, 'Anna', 'x', 0, 1, 5)")
            close()
        }
        val db = helper.runMigrationsAndValidate(DB, 4, true)
        db.query("SELECT name, firstMetOn FROM person WHERE id = 2").use {
            assertTrue(it.moveToFirst())
            assertEquals("Anna", it.getString(0))
            assertTrue("old people have no stored date", it.isNull(1))
        }
    }

    @Test
    fun version4To5AddsMoreDetailsAndArchiveColumns() {
        helper.createDatabase(DB, 4).apply {
            execSQL("INSERT INTO person (id, name, notes, isSelf, sortIndex, createdAt, firstMetOn) VALUES (2, 'Anna', 'x', 0, 1, 5, 19000)")
            close()
        }
        val db = helper.runMigrationsAndValidate(DB, 5, true)
        db.query("SELECT name, firstMetOn, nativeLanguage, birthDate, education, currentWork, askAbout, lastUpdatedAt, archivedAt FROM person WHERE id = 2").use {
            assertTrue(it.moveToFirst())
            assertEquals("Anna", it.getString(0))
            assertEquals(19_000L, it.getLong(1))
            (2..8).forEach { column -> assertTrue("column $column starts empty", it.isNull(column)) }
        }
        // Old people are not archived: they show in the list.
        db.query("SELECT COUNT(*) FROM person WHERE archivedAt IS NULL").use {
            assertTrue(it.moveToFirst())
            assertEquals(1, it.getInt(0))
        }
    }

    @Test
    fun version5To6CopiesTheSingleTabIntoTheNewTable() {
        helper.createDatabase(DB, 5).apply {
            execSQL("INSERT INTO tab (id, name, sortIndex) VALUES (1, 'Work', 0)")
            execSQL(
                "INSERT INTO person (id, name, notes, isSelf, sortIndex, createdAt, tabId) VALUES " +
                    "(1, 'Me', '', 1, 0, 0, NULL), (2, 'Anna', '', 0, 1, 5, 1), (3, 'Peter', '', 0, 2, 6, NULL)",
            )
            close()
        }
        val db = helper.runMigrationsAndValidate(DB, 6, true)
        db.query("SELECT personId, tabId FROM person_tab").use {
            assertEquals(1, it.count)
            assertTrue(it.moveToFirst())
            assertEquals(2L, it.getLong(0))
            assertEquals(1L, it.getLong(1))
        }
        db.query("SELECT COUNT(*) FROM person").use {
            it.moveToFirst()
            assertEquals(3, it.getInt(0))
        }
    }

    @Test
    fun version6To7KeepsRelationshipsAsTypeIdsAndMergesSameNamedTags() {
        helper.createDatabase(DB, 6).apply {
            execSQL(
                "INSERT INTO person (id, name, notes, isSelf, sortIndex, createdAt) VALUES " +
                    "(1, 'Me', '', 1, 0, 0), (2, 'Anna', '', 0, 1, 5), (3, 'Peter', '', 0, 2, 6)",
            )
            execSQL("INSERT INTO relationship (id, fromPersonId, toPersonId, type) VALUES (1, 2, 3, 'PARENT'), (2, 3, 2, 'GHOST')")
            execSQL("INSERT INTO tab (id, name, sortIndex) VALUES (1, 'Work', 0), (2, 'work ', 1), (3, 'Gym', 2)")
            execSQL("INSERT INTO person_tab (personId, tabId) VALUES (2, 1), (2, 2), (3, 2), (3, 3)")
            close()
        }
        val db = helper.runMigrationsAndValidate(DB, 7, true, Migration6To7)
        db.query("SELECT id, builtIn FROM relation_type ORDER BY id").use {
            assertEquals(9, it.count)
            it.moveToPosition(4)
            assertEquals(5L, it.getLong(0))
            assertEquals("PARENT", it.getString(1))
        }
        // PARENT keeps its meaning; an unknown name becomes OTHER (id 9).
        db.query("SELECT id, typeId FROM relationship ORDER BY id").use {
            assertTrue(it.moveToFirst())
            assertEquals(5L, it.getLong(1))
            assertTrue(it.moveToNext())
            assertEquals(9L, it.getLong(1))
        }
        // "work " is merged into "Work"; nobody loses a tag and nobody has it twice.
        db.query("SELECT id FROM tab ORDER BY id").use { assertEquals(2, it.count) }
        db.query("SELECT personId, tabId FROM person_tab ORDER BY personId, tabId").use {
            val rows = mutableListOf<Pair<Long, Long>>()
            while (it.moveToNext()) rows += it.getLong(0) to it.getLong(1)
            assertEquals(listOf(2L to 1L, 3L to 1L, 3L to 3L), rows)
        }
    }

    @Test
    fun version7To8AddsLearnRoundsAndKeepsPeople() {
        helper.createDatabase(DB, 7).apply {
            execSQL("INSERT INTO person (id, name, notes, isSelf, sortIndex, createdAt) VALUES (2, 'Anna', 'x', 0, 1, 5)")
            close()
        }
        val db = helper.runMigrationsAndValidate(DB, 8, true)
        db.query("SELECT name FROM person WHERE id = 2").use {
            assertTrue(it.moveToFirst())
            assertEquals("Anna", it.getString(0))
        }
        db.execSQL("INSERT INTO learn_round (finishedAt, known, total) VALUES (10, 7, 10)")
        db.query("SELECT known, total FROM learn_round").use {
            assertTrue(it.moveToFirst())
            assertEquals(7, it.getInt(0))
            assertEquals(10, it.getInt(1))
        }
    }

    @Test
    fun version8To9AddsEventsAndKeepsPeople() {
        helper.createDatabase(DB, 8).apply {
            execSQL("INSERT INTO person (id, name, notes, isSelf, sortIndex, createdAt) VALUES (2, 'Anna', 'x', 0, 1, 5)")
            close()
        }
        val db = helper.runMigrationsAndValidate(DB, 9, true)
        db.query("SELECT name FROM person WHERE id = 2").use {
            assertTrue(it.moveToFirst())
            assertEquals("Anna", it.getString(0))
        }
        db.execSQL("INSERT INTO event (id, day, note, createdAt, updatedAt) VALUES (1, 20000, 'Lunch', 1, 1)")
        db.execSQL("INSERT INTO event_person (eventId, personId) VALUES (1, 2)")
        db.query("SELECT e.note, l.personId FROM event e JOIN event_person l ON l.eventId = e.id").use {
            assertTrue(it.moveToFirst())
            assertEquals("Lunch", it.getString(0))
            assertEquals(2L, it.getLong(1))
        }
    }

    @Test
    fun version1To3InOneUpdate() {
        helper.createDatabase(DB, 1).apply {
            execSQL("INSERT INTO person (id, name, notes, isSelf, sortIndex, createdAt) VALUES (2, 'Anna', 'x', 0, 1, 5)")
            close()
        }
        val db = helper.runMigrationsAndValidate(DB, 8, true, Migration6To7)
        db.query("SELECT name FROM person WHERE id = 2").use {
            assertTrue(it.moveToFirst())
            assertEquals("Anna", it.getString(0))
        }
    }

    private companion object {
        const val DB = "migration-test.db"
    }
}
