package com.juandev.otobit.domain.model

data class Artist(val name: String, val songCount: Int, val artworkUri: String?)

/**
 * [coverUri] is a file path inside the app's storage (custom image); [coverPattern] seeds a generated pattern;
 * with neither set the cover is a collage of [artworks].
 */
data class Playlist(
    val id: Long,
    val name: String,
    val songCount: Int,
    val coverUri: String? = null,
    val coverPattern: Int? = null,
    val artworks: List<String> = emptyList(),
)

/** The first four distinct, non-null artworks: what a playlist collage shows. */
fun collageArtworks(uris: List<String?>): List<String> = uris.filterNotNull().distinct().take(4)

data class Album(val id: Long, val title: String, val artist: String, val songCount: Int, val artworkUri: String?)
