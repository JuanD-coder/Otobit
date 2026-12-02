package com.juandev.otobit.data.repository

import com.juandev.otobit.data.audio.AudioFingerprinter
import com.juandev.otobit.data.local.datastore.AcoustIdKeyStore
import com.juandev.otobit.data.remote.AcoustIdClient
import com.juandev.otobit.data.remote.InvalidAcoustIdKeyException
import com.juandev.otobit.domain.repository.AudioRecognizer
import com.juandev.otobit.domain.repository.RecognitionResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Key lookup, fingerprint of the audio, AcoustID lookup; never logs or returns the key or the fingerprint. */
@Singleton
class AudioRecognizerImpl @Inject constructor(
    private val keys: AcoustIdKeyStore,
    private val fingerprinter: AudioFingerprinter,
    private val client: AcoustIdClient,
) : AudioRecognizer {
    override val hasKey: Flow<Boolean> = keys.hasKey

    override suspend fun setKey(key: String?) = keys.set(key)

    override suspend fun recognize(uri: String, durationMs: Long): RecognitionResult {
        val key = keys.key() ?: return RecognitionResult.NoKey
        val fingerprint = try {
            fingerprinter.fingerprint(uri)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return RecognitionResult.Failed("The audio could not be read")
        }
        return try {
            val matches = client.lookup(key, fingerprint, maxOf(1, durationMs / 1000))
            if (matches.isEmpty()) RecognitionResult.NotFound else RecognitionResult.Found(matches)
        } catch (e: CancellationException) {
            throw e
        } catch (e: InvalidAcoustIdKeyException) {
            RecognitionResult.InvalidKey
        } catch (e: IOException) {
            RecognitionResult.Offline
        } catch (e: Exception) {
            RecognitionResult.Failed(e.message ?: "AcoustID lookup failed")
        }
    }
}
