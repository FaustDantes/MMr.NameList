package com.michalmarcin.namelist.ui.events

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.michalmarcin.namelist.data.repo.EventItem
import com.michalmarcin.namelist.data.repo.EventsRepository
import com.michalmarcin.namelist.platform.VoicePlayer
import com.michalmarcin.namelist.platform.VoiceStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class EventDetailUiState(
    val item: EventItem? = null,
    val playing: Boolean = false,
    val playFailed: Boolean = false,
    val isLoading: Boolean = true,
    /** The event is gone: deleted here, or not found. The screen closes. */
    val isGone: Boolean = false,
)

class EventDetailViewModel(
    private val repository: EventsRepository,
    private val voices: VoiceStore,
    private val player: VoicePlayer,
    handle: SavedStateHandle,
) : ViewModel() {

    private val id: Long = handle.get<Long>("id") ?: 0L
    private val playing = MutableStateFlow(false)
    private val playFailed = MutableStateFlow(false)

    val uiState: StateFlow<EventDetailUiState> =
        combine(repository.observeItem(id), playing, playFailed) { item, isPlaying, failed ->
            EventDetailUiState(item = item, playing = isPlaying, playFailed = failed, isLoading = false, isGone = item == null)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EventDetailUiState())

    fun togglePlay() {
        if (playing.value) {
            player.stop()
            playing.value = false
            return
        }
        val name = uiState.value.item?.event?.voiceFile ?: return
        try {
            player.play(voices.file(name)) { playing.value = false }
            playing.value = true
        } catch (e: Exception) {
            playFailed.value = true
        }
    }

    fun onPlayFailedShown() {
        playFailed.value = false
    }

    fun delete() {
        player.stop()
        viewModelScope.launch { repository.delete(id) }
    }

    override fun onCleared() {
        player.stop()
    }
}
