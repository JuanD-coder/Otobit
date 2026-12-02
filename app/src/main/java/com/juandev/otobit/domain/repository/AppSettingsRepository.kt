package com.juandev.otobit.domain.repository

import com.juandev.otobit.domain.model.LyricsAnimation
import com.juandev.otobit.domain.model.ReadingMode
import com.juandev.otobit.domain.model.SongSort
import com.juandev.otobit.domain.model.LibraryLayout
import com.juandev.otobit.domain.model.LibrarySection
import com.juandev.otobit.domain.model.ThemeSettings
import com.juandev.otobit.domain.model.UserProfile
import kotlinx.coroutines.flow.Flow

interface AppSettingsRepository {

    fun getThemeSettings(): Flow<ThemeSettings>

    suspend fun updateThemeSettings(transform: (ThemeSettings) -> ThemeSettings)

    fun getLibraryLayout(section: LibrarySection): Flow<LibraryLayout>

    suspend fun setLibraryLayout(section: LibrarySection, layout: LibraryLayout)

    fun getReadingMode(): Flow<ReadingMode>

    suspend fun setReadingMode(mode: ReadingMode)

    fun getLyricsAnimation(): Flow<LyricsAnimation>

    suspend fun setLyricsAnimation(animation: LyricsAnimation)

    fun getSongSort(): Flow<SongSort>

    suspend fun setSongSort(sort: SongSort)

    fun getProfile(): Flow<UserProfile>

    suspend fun setProfileName(name: String)

    /** Copies the picked image into app storage and uses it as the avatar; throws if that fails. */
    suspend fun setAvatarImage(sourceUri: String)

    suspend fun removeAvatar()

    /** ARGB seed color of the last artwork the theme was built from; null before any song with artwork played. */
    fun getLastSeedColor(): Flow<Int?>

    suspend fun setLastSeedColor(argb: Int)

}
