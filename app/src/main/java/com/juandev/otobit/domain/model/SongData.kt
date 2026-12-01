package com.juandev.otobit.domain.model

/** A song of the local library. URIs are kept as strings so the domain stays free of Android types. */
data class SongData(
    val id: Long,
    val title: String,
    val artist: String,
    val displayName: String,
    val data: String,
    val duration: Int,
    val uri: String,
    val artworkImgUri: String?,
    val album: String = "",
    val albumId: Long = 0L,
    val dateAddedSec: Long = 0L,
    val year: Int? = null,
    val trackNumber: Int? = null,
    val genre: String? = null,
    val albumArtist: String? = null,
) {
    /** The artist, or null for MediaStore's "<unknown>" placeholder and blank tags. */
    val knownArtist: String? get() = artist.takeIf { it.isNotBlank() && it != UNKNOWN_TAG }

    private companion object {
        const val UNKNOWN_TAG = "<unknown>"
    }
}
