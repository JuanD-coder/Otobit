package com.juandev.otobit.data.audio

/** Chromaprint fingerprint of the first two minutes of an audio file. */
fun interface AudioFingerprinter {
    /** Throws when the file cannot be read, decoded or is too short; cancellable. */
    suspend fun fingerprint(uri: String): String
}
