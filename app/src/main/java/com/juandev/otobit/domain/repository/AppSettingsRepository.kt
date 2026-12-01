package com.juandev.otobit.domain.repository

import com.juandev.otobit.domain.model.PermissionsPreferenceState
import com.juandev.otobit.domain.model.ReadingMode
import com.juandev.otobit.domain.model.ThemeSettings
import kotlinx.coroutines.flow.Flow

interface AppSettingsRepository {

    fun getPermissionStatus(): Flow<PermissionsPreferenceState>

    suspend fun savePermissionStatus(state: PermissionsPreferenceState)

    fun getThemeSettings(): Flow<ThemeSettings>

    suspend fun updateThemeSettings(transform: (ThemeSettings) -> ThemeSettings)

    fun getReadingMode(): Flow<ReadingMode>

    suspend fun setReadingMode(mode: ReadingMode)

}