package com.juandev.otobit.data.local.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.juandev.otobit.domain.model.ColorSource
import com.juandev.otobit.domain.model.PermissionsPreferenceState
import com.juandev.otobit.domain.model.PlayerBackground
import com.juandev.otobit.domain.model.LyricsAnimation
import com.juandev.otobit.domain.model.ReadingMode
import com.juandev.otobit.domain.model.ThemeMode
import com.juandev.otobit.domain.model.ThemeSettings
import com.juandev.otobit.domain.model.UserProfile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "user_preferences")

@Singleton
class AppSettingsLocalDataSource @Inject constructor(
    @ApplicationContext private val context: Context
) {

    internal object PreferencesKeys {
        val PERMISSIONS_READ_MEDIA_AUDIO = booleanPreferencesKey("permissions_read_media_audio")
        val PERMISSIONS_NOTIFICATION = booleanPreferencesKey("permissions_notification")
        val PERMISSIONS_READ_EXTERNAL_STORAGE = booleanPreferencesKey("permissions_read_external_storage") // Para compatibilidad con Android < 13
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val COLOR_SOURCE = stringPreferencesKey("color_source")
        val PLAYER_BACKGROUND = stringPreferencesKey("player_background")
        val LYRICS_READING_MODE = stringPreferencesKey("lyrics_reading_mode")
        val LYRICS_ANIMATION = stringPreferencesKey("lyrics_animation")
        val PROFILE_NAME = stringPreferencesKey("profile_name")
        val PROFILE_AVATAR = stringPreferencesKey("profile_avatar")
        val LAST_SEED_COLOR = intPreferencesKey("last_seed_color")
    }

    private val preferences: Flow<Preferences> = context.dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences()) // Emite preferencias vacías en caso de error
            } else {
                throw exception // Vuelve a lanzar otras excepciones
            }
        }

    val themeSettings: Flow<ThemeSettings> = preferences.map { it.toThemeSettings() }

    val readingMode: Flow<ReadingMode> = preferences.map { enumOrDefault(it[PreferencesKeys.LYRICS_READING_MODE], ReadingMode.ROMAJI) }

    suspend fun setReadingMode(mode: ReadingMode) {
        context.dataStore.edit { it[PreferencesKeys.LYRICS_READING_MODE] = mode.name }
    }

    val lyricsAnimation: Flow<LyricsAnimation> = preferences.map { enumOrDefault(it[PreferencesKeys.LYRICS_ANIMATION], LyricsAnimation.FOCUS) }

    suspend fun setLyricsAnimation(animation: LyricsAnimation) {
        context.dataStore.edit { it[PreferencesKeys.LYRICS_ANIMATION] = animation.name }
    }

    /** Read-modify-write inside one DataStore transaction, so quick consecutive changes never undo each other. */
    suspend fun updateThemeSettings(transform: (ThemeSettings) -> ThemeSettings) {
        context.dataStore.edit { prefs ->
            val settings = transform(prefs.toThemeSettings())
            prefs[PreferencesKeys.THEME_MODE] = settings.themeMode.name
            prefs[PreferencesKeys.COLOR_SOURCE] = settings.colorSource.name
            prefs[PreferencesKeys.PLAYER_BACKGROUND] = settings.playerBackground.name
        }
    }

    val lastSeedColor: Flow<Int?> = preferences.map { it[PreferencesKeys.LAST_SEED_COLOR] }

    suspend fun setLastSeedColor(argb: Int) {
        context.dataStore.edit { it[PreferencesKeys.LAST_SEED_COLOR] = argb }
    }

    val profile: Flow<UserProfile> = preferences.map {
        UserProfile(it[PreferencesKeys.PROFILE_NAME].orEmpty(), it[PreferencesKeys.PROFILE_AVATAR])
    }

    /** Read-modify-write inside one DataStore transaction, like [updateThemeSettings]. */
    suspend fun updateProfile(transform: (UserProfile) -> UserProfile) {
        context.dataStore.edit { prefs ->
            val profile = transform(UserProfile(prefs[PreferencesKeys.PROFILE_NAME].orEmpty(), prefs[PreferencesKeys.PROFILE_AVATAR]))
            prefs[PreferencesKeys.PROFILE_NAME] = profile.name
            profile.avatarPath?.let { prefs[PreferencesKeys.PROFILE_AVATAR] = it } ?: prefs.remove(PreferencesKeys.PROFILE_AVATAR)
        }
    }

    val permissionsState: Flow<PermissionsPreferenceState> = preferences
        .map { preferences ->
            PermissionsPreferenceState(
                mediaPermission = preferences[PreferencesKeys.PERMISSIONS_READ_MEDIA_AUDIO]
                    ?: false,
                notificationsPermission = preferences[PreferencesKeys.PERMISSIONS_NOTIFICATION]
                    ?: false,
                legacyRead = preferences[PreferencesKeys.PERMISSIONS_READ_EXTERNAL_STORAGE]
                    ?: false,
            )
        }

    suspend fun savePermissionsGrantedStatus(state: PermissionsPreferenceState) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.PERMISSIONS_READ_MEDIA_AUDIO] = state.mediaPermission
            preferences[PreferencesKeys.PERMISSIONS_NOTIFICATION] = state.notificationsPermission
            preferences[PreferencesKeys.PERMISSIONS_READ_EXTERNAL_STORAGE] = state.legacyRead
        }
    }

}

private fun Preferences.toThemeSettings(): ThemeSettings {
    val defaults = ThemeSettings()
    return ThemeSettings(
        themeMode = enumOrDefault(this[AppSettingsLocalDataSource.PreferencesKeys.THEME_MODE], defaults.themeMode),
        colorSource = enumOrDefault(this[AppSettingsLocalDataSource.PreferencesKeys.COLOR_SOURCE], defaults.colorSource),
        playerBackground = enumOrDefault(this[AppSettingsLocalDataSource.PreferencesKeys.PLAYER_BACKGROUND], defaults.playerBackground),
    )
}

/** Unknown or missing values (e.g. a renamed enum) fall back to the default instead of crashing. */
internal inline fun <reified T : Enum<T>> enumOrDefault(name: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: default
