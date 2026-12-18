# End-to-end tests

Tests that run the real app on an Android emulator (ADR-045). Code: `app/src/androidTest/java/com/michalmarcin/namelist/e2e/`. Workflow: `.github/workflows/e2e.yml`.

| # | Test | Set | What it proves |
|---|---|---|---|
| E01 | `SmokeTest.e01_theWelcomeDialogShowsOnlyOnce` | smoke | The welcome dialog shows on the first start and not again after the screen is rebuilt. |
| E02 | `SmokeTest.e02_addAPersonAndFindThemBySearch` | smoke | Add two people; search by the Conversation Spark finds only the right one. |
| E03 | `SmokeTest.e03_aTextEventWarnsOver400CharactersAndShowsInListAndCalendar` | smoke | Today is set; over 400 characters the warning and notice show and Save is off; a short note saves and shows in the list and the calendar. |
| E04 | `SmokeTest.e04_anEventFromAProfileHasThePersonAndShowsInTheirEventsTab` | smoke | The add icon in the profile opens the form with the person; the event shows in the person's Events tab with the count. |
| E05 | `SmokeTest.e05_recordAndSaveAVoiceNote` | smoke | Allow the microphone in the system dialog, record 3 seconds, save; the list shows the voice note. |
| E06 | `FullTest.e06_withoutTheMicrophoneTextNotesStillWork` | full | Refuse the microphone: a message shows and a text note still saves. |
| E07 | `FullTest.e07_recordingStopsByItselfAtTwoMinutes` | full | Recording stops at 2:00 without a tap. |
| E08 | `FullTest.e08_theDayCanBeChangedAndSetBackToToday` | full | The day picker opens; "Today" sets the day back. (No-future-days is a unit test.) |
| E09 | `FullTest.e09_deletingAPersonKeepsTheirEvent` | full | Delete a person: the event stays without them. |
| E10 | `FullTest.e10_archiveAndRestoreAPerson` | full | Archive by long press, restore from Settings > Archive. |
| E11 | `FullTest.e11_aLearningRoundIsSavedWithTheScore` | full | A learning round with 3 people ends with "3 of 3" and "Your first round". |
| E13 | `UpgradeTest.e13_anOldDatabaseIsMigratedAndThePeopleStay` | smoke | A database in the version 1 format is migrated when the app starts; the person is still there. |
| E13b | `UpgradeTest.e13b_everyMigrationIsValidOnTheRealSqlite` | smoke | Migrations 1 to 9 give exactly schema 9 on the emulator's SQLite. |
| E14 | `FullTest.e14_theAppSpeaksSlovak` | full | Switch to Slovak in Settings; the tabs are in Slovak. |
| E15 | `FullTest.e15_theEventFormKeepsItsTextWhenTheScreenIsRebuilt` | full | Title and note survive a rebuild of the screen (as after a rotation). |

Manual checks (not automated): E12 backup and import through the system file picker; the home-screen widget; camera and photo picker.
