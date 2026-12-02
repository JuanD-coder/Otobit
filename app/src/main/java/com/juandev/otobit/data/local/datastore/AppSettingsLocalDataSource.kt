package com.juandev.otobit.data.local.datastore

import kotlinx.coroutines.flow.first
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
import com.juandev.otobit.domain.model.PlayerBackground
import com.juandev.otobit.domain.model.LyricsAnimation
import com.juandev.otobit.domain.model.ReadingMode
import com.juandev.otobit.domain.model.SongSort
import com.juandev.otobit.domain.model.SongSortBy
import com.juandev.otobit.domain.model.ThemeMode
import com.juandev.otobit.domain.model.LibraryLayout
import com.juandev.otobit.domain.model.LibrarySection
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
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val COLOR_SOURCE = stringPreferencesKey("color_source")
        val PLAYER_BACKGROUND = stringPreferencesKey("player_background")
        val COLOR_STYLE = stringPreferencesKey("color_style")
        val ARTIST_SHAPE = stringPreferencesKey("artist_shape")
        fun libraryLayout(section: LibrarySection) = stringPreferencesKey("layout_${section.name.lowercase()}")
        val LYRICS_READING_MODE = stringPreferencesKey("lyrics_reading_mode")
        val LYRICS_ANIMATION = stringPreferencesKey("lyrics_animation")
        val SONG_SORT = stringPreferencesKey("song_sort")
        val SONG_SORT_DESCENDING = booleanPreferencesKey("song_sort_descending")
        val PROFILE_NAME = stringPreferencesKey("profile_name")
        val PROFILE_AVATAR = stringPreferencesKey("profile_avatar")
        val LAST_SEED_COLOR = intPreferencesKey("last_seed_color")
        /** What a backup carries; the avatar is a file. */
        val TEXTS = listOf(THEME_MODE, COLOR_SOURCE, PLAYER_BACKGROUND, COLOR_STYLE, ARTIST_SHAPE, LYRICS_READING_MODE, LYRICS_ANIMATION, SONG_SORT, PROFILE_NAME) +
            LibrarySection.entries.map(::libraryLayout)
    }

    /** The settings as a backup keeps them. */
    suspend fun snapshot(): Map<String, String> = context.dataStore.data.first().let { prefs ->
        PreferencesKeys.TEXTS.mapNotNull { key -> prefs[key]?.let { key.name to it } }.toMap() +
            listOfNotNull(prefs[PreferencesKeys.SONG_SORT_DESCENDING]?.let { PreferencesKeys.SONG_SORT_DESCENDING.name to "$it" })
    }

    /** Puts a [snapshot] back; what it doesn't have goes back to its default. */
    suspend fun restore(snapshot: Map<String, String>, avatarPath: String?) {
        context.dataStore.edit { prefs ->
            fun <T> put(key: Preferences.Key<T>, value: T?) { if (value == null) prefs.remove(key) else prefs[key] = value }
            PreferencesKeys.TEXTS.forEach { put(it, snapshot[it.name]) }
            put(PreferencesKeys.SONG_SORT_DESCENDING, snapshot[PreferencesKeys.SONG_SORT_DESCENDING.name]?.toBooleanStrictOrNull())
            put(PreferencesKeys.PROFILE_AVATAR, avatarPath)
        }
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

    val songSort: Flow<SongSort> = preferences.map {
        val by = enumOrDefault(it[PreferencesKeys.SONG_SORT], SongSortBy.TITLE)
        SongSort(by, it[PreferencesKeys.SONG_SORT_DESCENDING] ?: by.descendingFirst)
    }

    suspend fun setSongSort(sort: SongSort) {
        context.dataStore.edit { it[PreferencesKeys.SONG_SORT] = sort.by.name; it[PreferencesKeys.SONG_SORT_DESCENDING] = sort.descending }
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
            prefs[PreferencesKeys.COLOR_STYLE] = settings.colorStyle.name
            prefs[PreferencesKeys.ARTIST_SHAPE] = settings.artistShape.name
        }
    }

    fun libraryLayout(section: LibrarySection): Flow<LibraryLayout> = preferences.map {
        LibraryLayout.decode(it[PreferencesKeys.libraryLayout(section)], LibraryLayout.default(section))
    }

    suspend fun setLibraryLayout(section: LibrarySection, layout: LibraryLayout) {
        context.dataStore.edit { it[PreferencesKeys.libraryLayout(section)] = layout.encode() }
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


}

private fun Preferences.toThemeSettings(): ThemeSettings {
    val defaults = ThemeSettings()
    return ThemeSettings(
        themeMode = enumOrDefault(this[AppSettingsLocalDataSource.PreferencesKeys.THEME_MODE], defaults.themeMode),
        colorSource = enumOrDefault(this[AppSettingsLocalDataSource.PreferencesKeys.COLOR_SOURCE], defaults.colorSource),
        playerBackground = enumOrDefault(this[AppSettingsLocalDataSource.PreferencesKeys.PLAYER_BACKGROUND], defaults.playerBackground),
        colorStyle = enumOrDefault(this[AppSettingsLocalDataSource.PreferencesKeys.COLOR_STYLE], defaults.colorStyle),
        artistShape = enumOrDefault(this[AppSettingsLocalDataSource.PreferencesKeys.ARTIST_SHAPE], defaults.artistShape),
    )
}

/** Unknown or missing values (e.g. a renamed enum) fall back to the default instead of crashing. */
internal inline fun <reified T : Enum<T>> enumOrDefault(name: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: default
