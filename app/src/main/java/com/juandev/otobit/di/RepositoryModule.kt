package com.juandev.otobit.di

import com.juandev.otobit.core.player.PlayerConnection
import com.juandev.otobit.data.repository.AppSettingsRepositoryImpl
import com.juandev.otobit.data.repository.ListeningRepositoryImpl
import com.juandev.otobit.data.repository.LyricsRepositoryImpl
import com.juandev.otobit.data.repository.MetadataRepositoryImpl
import com.juandev.otobit.data.repository.PlaylistRepositoryImpl
import com.juandev.otobit.data.repository.SongRepositoryImpl
import com.juandev.otobit.domain.player.MusicPlayer
import com.juandev.otobit.domain.repository.AppSettingsRepository
import com.juandev.otobit.domain.repository.ListeningRepository
import com.juandev.otobit.domain.repository.LyricsRepository
import com.juandev.otobit.domain.repository.MetadataRepository
import com.juandev.otobit.domain.repository.PlaylistRepository
import com.juandev.otobit.domain.repository.SongRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindAppSettingsRepository(
        impl: AppSettingsRepositoryImpl
    ): AppSettingsRepository

    @Binds
    @Singleton
    abstract fun bindSongRepository(
        songRepositoryImpl: SongRepositoryImpl
    ): SongRepository

    @Binds
    abstract fun bindMusicPlayer(playerConnection: PlayerConnection): MusicPlayer

    @Binds
    abstract fun bindPlaylistFiles(impl: com.juandev.otobit.data.repository.PlaylistFilesImpl): com.juandev.otobit.domain.repository.PlaylistFiles

    @Binds
    abstract fun bindBackupRepository(impl: com.juandev.otobit.data.backup.BackupRepositoryImpl): com.juandev.otobit.domain.repository.BackupRepository

    @Binds
    @Singleton
    abstract fun bindPlaylistRepository(impl: PlaylistRepositoryImpl): PlaylistRepository

    @Binds
    @Singleton
    abstract fun bindLyricsRepository(impl: LyricsRepositoryImpl): LyricsRepository

    @Binds
    @Singleton
    abstract fun bindListeningRepository(impl: ListeningRepositoryImpl): ListeningRepository

    @Binds
    @Singleton
    abstract fun bindMetadataRepository(impl: MetadataRepositoryImpl): MetadataRepository

}
