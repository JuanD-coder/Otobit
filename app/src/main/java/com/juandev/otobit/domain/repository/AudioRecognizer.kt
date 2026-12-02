package com.juandev.otobit.domain.repository

import kotlinx.coroutines.flow.Flow

/** A recording the audio may be; [score] is 0..1. [recordingId] is the MusicBrainz recording id. */
data class RecordingMatch(
    val recordingId: String,
    val score: Double,
    val title: String?,
    val artist: String?,
    val album: String?,
)

sealed interface RecognitionResult {
    /** Best first. */
    data class Found(val matches: List<RecordingMatch>) : RecognitionResult
    data object NotFound : RecognitionResult
    /** The user has not set an AcoustID key. */
    data object NoKey : RecognitionResult
    /** AcoustID rejected the key. */
    data object InvalidKey : RecognitionResult
    data object Offline : RecognitionResult
    data class Failed(val message: String) : RecognitionResult
}

/** Recognizes a song from its audio: a Chromaprint fingerprint looked up in AcoustID with the user's own key. */
interface AudioRecognizer {
    val hasKey: Flow<Boolean>

    /** Null or blank removes the key. */
    suspend fun setKey(key: String?)

    suspend fun recognize(uri: String, durationMs: Long): RecognitionResult
}
