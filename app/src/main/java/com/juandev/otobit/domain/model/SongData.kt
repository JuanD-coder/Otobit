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
)
