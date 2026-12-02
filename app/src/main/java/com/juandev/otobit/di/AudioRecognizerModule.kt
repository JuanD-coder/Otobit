package com.juandev.otobit.di

import com.juandev.otobit.data.audio.AudioFingerprinter
import com.juandev.otobit.data.audio.MediaCodecFingerprinter
import com.juandev.otobit.data.repository.AudioRecognizerImpl
import com.juandev.otobit.domain.repository.AudioRecognizer
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** AcoustIdClient and AcoustIdKeyStore are `@Inject`-constructed; only the two ports need a binding. */
@Module
@InstallIn(SingletonComponent::class)
abstract class AudioRecognizerModule {
    @Binds @Singleton abstract fun bindRecognizer(impl: AudioRecognizerImpl): AudioRecognizer
    @Binds abstract fun bindFingerprinter(impl: MediaCodecFingerprinter): AudioFingerprinter
}
