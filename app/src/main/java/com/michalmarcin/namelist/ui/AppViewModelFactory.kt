package com.michalmarcin.namelist.ui

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.michalmarcin.namelist.App
import com.michalmarcin.namelist.AppContainer
import com.michalmarcin.namelist.ui.archive.ArchiveViewModel
import com.michalmarcin.namelist.ui.events.EventDetailViewModel
import com.michalmarcin.namelist.ui.events.EventEditViewModel
import com.michalmarcin.namelist.ui.events.EventsViewModel
import com.michalmarcin.namelist.ui.learn.LearnViewModel
import com.michalmarcin.namelist.ui.map.MapViewModel
import com.michalmarcin.namelist.ui.people.PeopleViewModel
import com.michalmarcin.namelist.ui.person.PersonDetailViewModel
import com.michalmarcin.namelist.ui.person.PersonEditViewModel
import com.michalmarcin.namelist.ui.relationtypes.ManageRelationTypesViewModel
import com.michalmarcin.namelist.ui.settings.SettingsViewModel
import com.michalmarcin.namelist.ui.tabs.ManageTabsViewModel

/** Creates all ViewModels from the [AppContainer] (ADR-002). */
val AppViewModelFactory: ViewModelProvider.Factory = viewModelFactory {
    initializer {
        PeopleViewModel(container().peopleRepository, container().tabsRepository, createSavedStateHandle(), container().settingsStore)
    }
    initializer {
        PersonDetailViewModel(
            container().peopleRepository,
            container().tabsRepository,
            container().relationshipsRepository,
            container().relationTypesRepository,
            createSavedStateHandle(),
            container().eventsRepository,
        )
    }
    initializer {
        PersonEditViewModel(
            container().peopleRepository,
            container().tabsRepository,
            container().photoStore,
            container().locationProvider,
            createSavedStateHandle(),
        )
    }
    initializer { ArchiveViewModel(container().peopleRepository) }
    initializer { EventsViewModel(container().eventsRepository, container().settingsStore) }
    initializer {
        EventEditViewModel(
            container().eventsRepository,
            container().voiceStore,
            container().newVoiceRecorder(),
            container().newVoicePlayer(),
            createSavedStateHandle(),
        )
    }
    initializer {
        EventDetailViewModel(container().eventsRepository, container().voiceStore, container().newVoicePlayer(), createSavedStateHandle())
    }
    initializer { LearnViewModel(container().learnRepository) }
    initializer { ManageTabsViewModel(container().tabsRepository) }
    initializer { ManageRelationTypesViewModel(container().relationTypesRepository) }
    initializer { MapViewModel(container().peopleRepository, createSavedStateHandle()) }
    initializer { SettingsViewModel(container().settingsStore, container().backupManager, container().backupPasswordStore) }
}

private fun CreationExtras.container(): AppContainer =
    (this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as App).container
