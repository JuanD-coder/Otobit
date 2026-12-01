package com.juandev.otobit.di

import android.content.Context
import androidx.room.Room
import com.juandev.otobit.data.local.datastore.AppSettingsLocalDataSource
import com.juandev.otobit.data.local.db.OtobitDatabase
import com.juandev.otobit.data.local.db.PlaylistDao
import com.juandev.otobit.data.local.db.SongDao
import dagger.Module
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

}