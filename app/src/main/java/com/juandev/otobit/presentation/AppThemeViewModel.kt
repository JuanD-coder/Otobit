package com.juandev.otobit.presentation

import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.juandev.otobit.core.theme.ArtworkColorExtractor
import com.juandev.otobit.domain.model.ThemeSettings
import com.juandev.otobit.domain.player.MusicPlayer
import com.juandev.otobit.domain.repository.AppSettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** App-wide theme inputs: the user's theme settings and the seed color of the playing song's artwork. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AppThemeViewModel @Inject constructor(
    settingsRepository: AppSettingsRepository,
    player: MusicPlayer,
    artworkColorExtractor: ArtworkColorExtractor,
) : ViewModel() {

    val settings: StateFlow<ThemeSettings> = settingsRepository.getThemeSettings()
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeSettings())

    val seedColor: StateFlow<Color?> = player.state
        .map { state -> state.queue.firstOrNull { it.index == state.currentIndex }?.artworkUri }
        .distinctUntilChanged()
        .mapLatest { artworkColorExtractor.seedColor(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
}
