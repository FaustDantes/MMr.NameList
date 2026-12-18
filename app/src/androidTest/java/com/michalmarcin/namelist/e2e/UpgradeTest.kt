package com.michalmarcin.namelist.e2e

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.michalmarcin.namelist.MainActivity
import com.michalmarcin.namelist.data.db.AppDatabase
import com.michalmarcin.namelist.data.db.Migration6To7
import com.michalmarcin.namelist.data.db.PersonTabMigration
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * E2E 13: an update keeps the data. The app's own database file is written in the format of version 1,
 * then the app starts, runs every migration on the phone's real SQLite and shows the people (ADR-045).
 */
@Smoke
@RunWith(AndroidJUnit4::class)
class UpgradeTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        listOf(PersonTabMigration()),
    )

    private val robot = Robot(compose)

    @Test
    fun e13_anOldDatabaseIsMigratedAndThePeopleStay() {
        helper.createDatabase(AppDatabase.NAME, 1).apply {
            execSQL(
                "INSERT INTO person (id, name, notes, photoFile, isSelf, sortIndex, createdAt) VALUES " +
                    "(1, 'Me', '', NULL, 1, 0, 0), (2, 'Anna From Version One', 'met in Brno', NULL, 0, 1, 5)",
            )
            close()
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            robot.start()
            robot.waitForText("Anna From Version One")
            robot.openPerson("Anna From Version One")
            robot.click("profileTab-events")
            robot.waitForTag("personNoEvents")
        }
    }

    @Test
    fun e13b_everyMigrationIsValidOnTheRealSqlite() {
        helper.createDatabase(CHECK_DB, 1).close()
        helper.runMigrationsAndValidate(CHECK_DB, 9, true, Migration6To7).close()
    }

    private companion object {
        const val CHECK_DB = "migration-check.db"
    }
}
