package com.juandev.otobit.di

import com.juandev.otobit.data.repository.MetadataSearchRepositoryImpl
import com.juandev.otobit.domain.repository.MetadataSearchRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** MusicBrainzClient is `@Inject`-constructed on the app's OkHttpClient; only the port needs a binding. */
@Module
@InstallIn(SingletonComponent::class)
abstract class MetadataModule {
    @Binds
    @Singleton
    abstract fun bindMetadataSearchRepository(impl: MetadataSearchRepositoryImpl): MetadataSearchRepository
}
