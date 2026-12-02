package com.juandev.otobit.data.repository

import android.content.Context
import android.net.Uri
import com.juandev.otobit.data.files.copyToFileAtomically
import com.juandev.otobit.data.local.datastore.AppSettingsLocalDataSource
import com.juandev.otobit.domain.model.LyricsAnimation
import com.juandev.otobit.domain.model.ReadingMode
import com.juandev.otobit.domain.model.SongSort
import com.juandev.otobit.domain.model.LibraryLayout
import com.juandev.otobit.domain.model.LibrarySection
import com.juandev.otobit.domain.model.ThemeSettings
import com.juandev.otobit.domain.model.UserProfile
import com.juandev.otobit.domain.repository.AppSettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppSettingsRepositoryImpl @Inject constructor(
    private val localDataSource: AppSettingsLocalDataSource,
    @ApplicationContext private val context: Context,
) : AppSettingsRepository {

    override fun getThemeSettings(): Flow<ThemeSettings> = localDataSource.themeSettings

    override suspend fun updateThemeSettings(transform: (ThemeSettings) -> ThemeSettings) =
        localDataSource.updateThemeSettings(transform)

    override fun getLibraryLayout(section: LibrarySection): Flow<LibraryLayout> = localDataSource.libraryLayout(section)

    override suspend fun setLibraryLayout(section: LibrarySection, layout: LibraryLayout) = localDataSource.setLibraryLayout(section, layout)

    override fun getReadingMode(): Flow<ReadingMode> = localDataSource.readingMode

    override suspend fun setReadingMode(mode: ReadingMode) = localDataSource.setReadingMode(mode)

    override fun getLyricsAnimation(): Flow<LyricsAnimation> = localDataSource.lyricsAnimation

    override suspend fun setLyricsAnimation(animation: LyricsAnimation) = localDataSource.setLyricsAnimation(animation)

    override fun getSongSort(): Flow<SongSort> = localDataSource.songSort

    override suspend fun setSongSort(sort: SongSort) = localDataSource.setSongSort(sort)

    private val avatarFile get() = File(File(context.filesDir, "profile"), "avatar.jpg")

    override fun getLastSeedColor(): Flow<Int?> = localDataSource.lastSeedColor

    override suspend fun setLastSeedColor(argb: Int) = localDataSource.setLastSeedColor(argb)

    override fun getProfile(): Flow<UserProfile> = localDataSource.profile

    override suspend fun setProfileName(name: String) = localDataSource.updateProfile { it.copy(name = name.trim()) }

    override suspend fun setAvatarImage(sourceUri: String) {
        val file = withContext(Dispatchers.IO) {
            val input = context.contentResolver.openInputStream(Uri.parse(sourceUri)) ?: error("Cannot open $sourceUri")
            avatarFile.also { input.copyToFileAtomically(it) }
        }
        localDataSource.updateProfile { it.copy(avatarPath = file.absolutePath) }
    }

    override suspend fun removeAvatar() {
        localDataSource.updateProfile { it.copy(avatarPath = null) }
        withContext(Dispatchers.IO) { avatarFile.delete() }
    }

}
