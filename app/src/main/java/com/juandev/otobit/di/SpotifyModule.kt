package com.juandev.otobit.di

import com.juandev.otobit.data.local.datastore.SpotifyCredentialsRepositoryImpl
import com.juandev.otobit.data.security.KeystoreCipher
import com.juandev.otobit.data.security.SecretCipher
import com.juandev.otobit.domain.repository.SpotifyCredentialsRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class SpotifyModule {
    @Binds @Singleton abstract fun bindCipher(impl: KeystoreCipher): SecretCipher
    @Binds @Singleton abstract fun bindCredentials(impl: SpotifyCredentialsRepositoryImpl): SpotifyCredentialsRepository
}
