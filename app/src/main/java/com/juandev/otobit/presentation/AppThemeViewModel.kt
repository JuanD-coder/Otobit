package com.juandev.otobit.presentation

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.juandev.otobit.core.theme.ArtworkSeedSource
import com.juandev.otobit.domain.model.ThemeSettings
import com.juandev.otobit.domain.player.MusicPlayer
import com.juandev.otobit.domain.repository.AppSettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * App-wide theme inputs: the user's theme settings and the seed color of the last playing artwork.
 * The seed starts from the remembered one, so the app opens with the last song's colors.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AppThemeViewModel @Inject constructor(
    private val settingsRepository: AppSettingsRepository,
    player: MusicPlayer,
    seedSource: ArtworkSeedSource,
) : ViewModel() {

    val settings: StateFlow<ThemeSettings> = settingsRepository.getThemeSettings()
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeSettings())

    val seedColor: StateFlow<Color?> = flow {
        val remembered = settingsRepository.getLastSeedColor().first()
        remembered?.let { emit(Color(it)) }
        emitAll(
            player.state
                .map { state -> state.queue.firstOrNull { it.index == state.currentIndex }?.artworkUri }
                .distinctUntilChanged()
                .mapLatest { seedSource.seedColor(it) }
                .filterNotNull() // a song without artwork keeps the previous colors instead of dropping the palette
                .onEach { settingsRepository.setLastSeedColor(it.toArgb()) },
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
}
