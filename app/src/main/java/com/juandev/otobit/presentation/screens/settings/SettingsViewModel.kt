package com.juandev.otobit.presentation.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.juandev.otobit.domain.model.ThemeSettings
import com.juandev.otobit.domain.repository.AppSettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: AppSettingsRepository,
) : ViewModel() {

    val settings: StateFlow<ThemeSettings> = settingsRepository.getThemeSettings()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThemeSettings())

    fun update(transform: (ThemeSettings) -> ThemeSettings) {
        viewModelScope.launch { settingsRepository.saveThemeSettings(transform(settings.value)) }
    }
}
