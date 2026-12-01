package com.juandev.otobit.data.repository

import com.juandev.otobit.data.local.datastore.AppSettingsLocalDataSource
import com.juandev.otobit.domain.model.PermissionsPreferenceState
import com.juandev.otobit.domain.model.ReadingMode
import com.juandev.otobit.domain.model.ThemeSettings
import com.juandev.otobit.domain.repository.AppSettingsRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppSettingsRepositoryImpl @Inject constructor(
    private val localDataSource: AppSettingsLocalDataSource
) : AppSettingsRepository {

    override fun getPermissionStatus(): Flow<PermissionsPreferenceState> {
        return localDataSource.permissionsState
    }

    override suspend fun savePermissionStatus(state: PermissionsPreferenceState) {
        localDataSource.savePermissionsGrantedStatus(state)
    }

    override fun getThemeSettings(): Flow<ThemeSettings> = localDataSource.themeSettings

    override suspend fun updateThemeSettings(transform: (ThemeSettings) -> ThemeSettings) =
        localDataSource.updateThemeSettings(transform)

    override fun getReadingMode(): Flow<ReadingMode> = localDataSource.readingMode

    override suspend fun setReadingMode(mode: ReadingMode) = localDataSource.setReadingMode(mode)

}