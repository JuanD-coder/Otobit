package com.juandev.otobit.presentation.screens.settings

import kotlinx.coroutines.flow.map
import com.juandev.otobit.domain.player.QueueItem
import com.juandev.otobit.domain.player.MusicPlayer
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.juandev.otobit.domain.model.LyricsAnimation
import com.juandev.otobit.domain.model.ReadingMode
import com.juandev.otobit.domain.model.ThemeSettings
import com.juandev.otobit.domain.model.UserProfile
import com.juandev.otobit.presentation.ui.components.IMAGE_ERROR_MESSAGE
import com.juandev.otobit.domain.repository.AppSettingsRepository
import com.juandev.otobit.domain.repository.AudioRecognizer
import com.juandev.otobit.domain.repository.SpotifyConnectResult
import com.juandev.otobit.domain.repository.SpotifyCredentials
import com.juandev.otobit.domain.repository.SpotifyCredentialsRepository
import com.juandev.otobit.domain.repository.SpotifyStatus
import kotlinx.coroutines.flow.MutableStateFlow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: AppSettingsRepository,
    private val spotify: SpotifyCredentialsRepository,
    private val recognizer: AudioRecognizer,
    player: MusicPlayer,
) : ViewModel() {

    /** The song the previews show; null when nothing plays. */
    val nowPlaying: StateFlow<QueueItem?> = player.state.map { it.queue.getOrNull(it.currentIndex) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val settings: StateFlow<ThemeSettings> = settingsRepository.getThemeSettings()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThemeSettings())

    fun update(transform: (ThemeSettings) -> ThemeSettings) {
        viewModelScope.launch { settingsRepository.updateThemeSettings(transform) }
    }

    val readingMode: StateFlow<ReadingMode> = settingsRepository.getReadingMode()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReadingMode.ROMAJI)

    fun setReadingMode(mode: ReadingMode) {
        viewModelScope.launch { settingsRepository.setReadingMode(mode) }
    }

    val lyricsAnimation: StateFlow<LyricsAnimation> = settingsRepository.getLyricsAnimation()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LyricsAnimation.FOCUS)

    fun setLyricsAnimation(animation: LyricsAnimation) {
        viewModelScope.launch { settingsRepository.setLyricsAnimation(animation) }
    }

    val profile: StateFlow<UserProfile> = settingsRepository.getProfile()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserProfile())

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    fun setName(name: String) {
        viewModelScope.launch { settingsRepository.setProfileName(name) }
    }

    fun setAvatar(sourceUri: String) {
        viewModelScope.launch {
            try {
                settingsRepository.setAvatarImage(sourceUri)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _messages.trySend(IMAGE_ERROR_MESSAGE)
            }
        }
    }

    fun removeAvatar() {
        viewModelScope.launch { settingsRepository.removeAvatar() }
    }

    /** Last "Test & save" outcome; the status line reads Invalid credentials after a rejection. */
    enum class SpotifyAttempt { IDLE, TESTING, INVALID, UNREACHABLE, STORE_FAILED }

    val spotifyStatus: StateFlow<SpotifyStatus> = spotify.status
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SpotifyStatus.NOT_CONNECTED)

    private val _spotifyAttempt = MutableStateFlow(SpotifyAttempt.IDLE)
    val spotifyAttempt: StateFlow<SpotifyAttempt> = _spotifyAttempt

    fun resetSpotifyAttempt() { _spotifyAttempt.value = SpotifyAttempt.IDLE }

    /** Stores the credentials only if Spotify grants a token for them. */
    fun connectSpotify(clientId: String, clientSecret: String) {
        if (_spotifyAttempt.value == SpotifyAttempt.TESTING) return
        _spotifyAttempt.value = SpotifyAttempt.TESTING
        viewModelScope.launch {
            _spotifyAttempt.value = when (spotify.connect(SpotifyCredentials(clientId.trim(), clientSecret.trim()))) {
                SpotifyConnectResult.CONNECTED -> SpotifyAttempt.IDLE
                SpotifyConnectResult.INVALID -> SpotifyAttempt.INVALID
                SpotifyConnectResult.UNREACHABLE -> SpotifyAttempt.UNREACHABLE
                SpotifyConnectResult.STORE_FAILED -> SpotifyAttempt.STORE_FAILED
            }
        }
    }

    fun disconnectSpotify() {
        viewModelScope.launch { spotify.disconnect(); _spotifyAttempt.value = SpotifyAttempt.IDLE }
    }

    /** Whether the user's AcoustID key is stored (the key itself is never read back). */
    val audioKeySet: StateFlow<Boolean> = recognizer.hasKey
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** Stores the key; blank removes it. */
    fun setAudioKey(key: String?) {
        viewModelScope.launch { recognizer.setKey(key?.trim()) }
    }
}
