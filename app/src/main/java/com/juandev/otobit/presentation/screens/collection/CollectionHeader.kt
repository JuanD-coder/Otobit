package com.juandev.otobit.presentation.screens.collection

import com.juandev.otobit.core.player.songCountLabel
import com.juandev.otobit.domain.model.Album
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.model.pickAlbumTitle
import com.juandev.otobit.presentation.screens.player.queueDurationLabel

/** "12 songs · 1 hr 5 min". The year is not in the library cache, so it is left out. */
fun collectionMeta(songs: List<SongData>): String =
    "${songCountLabel(songs.size)} · ${queueDurationLabel(songs.sumOf { it.duration.toLong() })}"

/** The albums an artist's songs belong to, in first-seen order; songs without an album id are skipped. */
fun artistAlbums(songs: List<SongData>): List<Album> =
    songs.filter { it.albumId != 0L }.groupBy { it.albumId }.map { (id, list) ->
        albumOf(id, list)
    }

private fun albumOf(id: Long, songs: List<SongData>) =
    Album(id, pickAlbumTitle(songs.map { it.album }), songs.first().artist, songs.size, songs.first().artworkImgUri)

/** One album of an artist as the library knows it: [year] is the newest song year, null when none is tagged. */
data class AlbumEntry(val album: Album, val year: Int?, val durationMs: Long)

fun albumEntries(songs: List<SongData>): List<AlbumEntry> =
    songs.filter { it.albumId != 0L }.groupBy { it.albumId }.map { (id, list) ->
        AlbumEntry(
            albumOf(id, list),
            list.mapNotNull { it.year }.maxOrNull(),
            list.sumOf { it.duration.toLong() },
        )
    }

/** At most this many local tracks and a release is shown as a single/EP: the library holds no release type. */
const val MAX_SINGLE_TRACKS = 6

/** The artist's releases newest first (untagged years last): [albums], [singles] (short releases) and the [latest]. */
data class Discography(val albums: List<AlbumEntry>, val singles: List<AlbumEntry>, val latest: AlbumEntry?)

fun discography(songs: List<SongData>): Discography {
    val all = albumEntries(songs).sortedWith(compareByDescending<AlbumEntry> { it.year ?: Int.MIN_VALUE }.thenBy { it.album.title.lowercase() })
    val (singles, albums) = all.partition { it.album.songCount <= MAX_SINGLE_TRACKS }
    return Discography(albums, singles, all.firstOrNull()?.takeIf { it.year != null })
}

/** "2 albums · 14 songs · 1 hr 5 min". */
fun artistMeta(songs: List<SongData>): String {
    val albums = artistAlbums(songs).size
    return "$albums ${if (albums == 1) "album" else "albums"} · ${collectionMeta(songs)}"
}

/** "Album · 2008 · 12 tracks · 1 hr 5 min"; the year is left out when no song has one. */
fun albumMeta(songs: List<SongData>): String = listOfNotNull(
    "Album",
    songs.mapNotNull { it.year }.maxOrNull()?.toString(),
    "${songs.size} ${if (songs.size == 1) "track" else "tracks"}",
    queueDurationLabel(songs.sumOf { it.duration.toLong() }),
).joinToString(" · ")
