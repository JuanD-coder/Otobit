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

/** The first nine distinct, non-null artworks: what a playlist collage shows. */
fun collageArtworks(uris: List<String?>): List<String> = uris.filterNotNull().distinct().take(9)

/** The songs of an album as it plays: by track number, those without one at the end by title. */
// ponytail: the disc number isn't kept, so the discs of a set are mixed; store it if someone has one.
fun albumOrder(songs: List<SongData>): List<SongData> =
    songs.sortedWith(compareBy<SongData> { it.trackNumber ?: Int.MAX_VALUE }.thenBy { it.title.lowercase() })

/** The numbers shown next to the songs of an album: the real ones, or a plain count when some are missing or repeated. */
fun trackLabels(songs: List<SongData>): List<Int> {
    val real = songs.mapNotNull { it.trackNumber?.takeIf { n -> n > 0 } }
    return if (real.size == songs.size && real.distinct().size == real.size) real else songs.indices.map { it + 1 }
}

data class Album(val id: Long, val title: String, val artist: String, val songCount: Int, val artworkUri: String?)
