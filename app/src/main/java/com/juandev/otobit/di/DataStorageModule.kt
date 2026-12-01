package com.juandev.otobit.di

import android.content.Context
import androidx.room.Room
import com.juandev.otobit.data.local.datastore.AppSettingsLocalDataSource
import com.juandev.otobit.data.local.db.OtobitDatabase
import com.juandev.otobit.data.local.db.ListeningDao
import com.juandev.otobit.data.local.db.LyricsDao
import com.juandev.otobit.data.local.db.PlaylistDao
import com.juandev.otobit.data.local.db.SongDao
import com.juandev.otobit.data.local.db.SongMetadataDao
import com.juandev.otobit.data.local.db.ArtistProfileDao
import dagger.Module
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataStorageModule {

    @Provides
    @Singleton
    fun provideAppSettingsLocalDataSource(@ApplicationContext appContext: Context): AppSettingsLocalDataSource {
        return AppSettingsLocalDataSource(appContext)
    }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext appContext: Context): OtobitDatabase =
        Room.databaseBuilder(appContext, OtobitDatabase::class.java, "otobit.db").build()

    @Provides
    fun provideSongDao(database: OtobitDatabase): SongDao = database.songDao()

    @Provides
    fun providePlaylistDao(database: OtobitDatabase): PlaylistDao = database.playlistDao()

    @Provides
    fun provideLyricsDao(database: OtobitDatabase): LyricsDao = database.lyricsDao()

    @Provides
    fun provideListeningDao(database: OtobitDatabase): ListeningDao = database.listeningDao()

    @Provides
    fun provideSongMetadataDao(database: OtobitDatabase): SongMetadataDao = database.songMetadataDao()

    @Provides
    fun provideArtistProfileDao(database: OtobitDatabase): ArtistProfileDao = database.artistProfileDao()

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

}