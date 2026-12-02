package com.juandev.otobit.core.playlist

import com.juandev.otobit.core.audio.chromaprint.Chromaprint
import com.juandev.otobit.core.metadata.MatchScorer
import com.juandev.otobit.core.metadata.MetadataCandidate
import com.juandev.otobit.core.metadata.queryFrom
import com.juandev.otobit.core.metadata.splitArtistTitle
import com.juandev.otobit.domain.model.SongData
import kotlin.math.abs

/** A song as a playlist file tells it. [fingerprint] is its Chromaprint, in files Otobit wrote. */
data class PlaylistEntry(
    val title: String,
    val artist: String?,
    val album: String?,
    val durationMs: Long?,
    val path: String,
    val fingerprint: String? = null,
) {
    val fileName: String get() = path.substringAfterLast('/').substringAfterLast('\\')

    companion object {
        fun of(song: SongData, fingerprint: String?) =
            PlaylistEntry(song.title, song.knownArtist, song.album.ifBlank { null }, song.duration.toLong(), song.data, fingerprint)
    }
}

data class PlaylistFile(val name: String, val entries: List<PlaylistEntry>)

private const val HEADER = "#EXTM3U"
private const val NAME = "#PLAYLIST:"
private const val INFO = "#EXTINF:"
private const val ALBUM = "#EXTALB:"
// Other players skip the lines they don't know.
private const val TITLE = "#OTOBIT-TITLE:"
private const val ARTIST = "#OTOBIT-ARTIST:"
private const val LENGTH = "#OTOBIT-MS:"
private const val FINGERPRINT = "#OTOBIT-FP:"
private const val MAX_ENTRIES = 10_000

/** An M3U8 list any player opens, with what Otobit needs to find the songs again somewhere else. */
fun writePlaylist(name: String, entries: List<PlaylistEntry>): String = buildString {
    fun line(text: String) { append(text.replace(Regex("[\\r\\n]+"), " ")).append('\n') }
    line(HEADER)
    line(NAME + name)
    entries.forEach { e ->
        line(INFO + (e.durationMs?.let { it / 1000 } ?: -1) + "," + listOfNotNull(e.artist, e.title).joinToString(" - "))
        line(TITLE + e.title)
        e.artist?.let { line(ARTIST + it) }
        e.album?.let { line(ALBUM + it) }
        e.durationMs?.let { line(LENGTH + it) }
        e.fingerprint?.let { line(FINGERPRINT + it) }
        line(e.path)
    }
}

/** Reads any M3U list; a file that isn't one has no entries. [fileName] names a list that has no name. */
fun readPlaylist(text: String, fileName: String): PlaylistFile {
    val empty = PlaylistFile(fileName.substringBeforeLast('.').ifBlank { "Playlist" }, emptyList())
    if ('\u0000' in text) return empty
    var name = empty.name
    val entries = mutableListOf<PlaylistEntry>()
    val tags = mutableMapOf<String, String>()
    for (raw in text.removePrefix("\uFEFF").lineSequence()) {
        val line = raw.trim()
        if (line.isEmpty()) continue
        if (line.startsWith('#')) {
            if (line.startsWith(NAME)) name = line.removePrefix(NAME).trim().ifEmpty { name }
            listOf(INFO, TITLE, ARTIST, ALBUM, LENGTH, FINGERPRINT).firstOrNull(line::startsWith)?.let { tags[it] = line.removePrefix(it).trim() }
            continue
        }
        if (entries.size == MAX_ENTRIES) break
        entries += entry(line, tags)
        tags.clear()
    }
    return PlaylistFile(name, entries)
}

private fun entry(path: String, tags: Map<String, String>): PlaylistEntry {
    val info = tags[INFO]
    val seconds = info?.substringBefore(',')?.trim()?.substringBefore(' ')?.toDoubleOrNull()?.takeIf { it > 0 }
    val shown = tags[TITLE] ?: info?.substringAfter(',', "")?.trim()?.ifEmpty { null } ?: path.substringAfterLast('/').substringAfterLast('\\')
    val query = queryFrom(shown, tags[ARTIST], tags[ALBUM])
    val read = if (tags[TITLE] != null) query.copy(title = shown) else splitArtistTitle(query) ?: query
    return PlaylistEntry(read.title, read.artist, read.album, tags[LENGTH]?.toLongOrNull()?.takeIf { it > 0 } ?: seconds?.let { (it * 1000).toLong() }, path, tags[FINGERPRINT]?.ifEmpty { null })
}

private const val SAME_LENGTH_MS = 3_000L
private const val TITLE_ONLY = 95.0
private const val SAME_SOUND = 0.8
private const val FEW_SOUNDS = 16

/** Silence and a single tone are the same in any file. */
private fun tellsSomething(fingerprint: IntArray) = fingerprint.distinct().size >= FEW_SOUNDS

/**
 * The songs of [library] a list talks about, in its order and once each: the same file, else the one that looks the
 * most like it, else the one that sounds the same. What isn't there is left out.
 */
suspend fun matchPlaylist(
    entries: List<PlaylistEntry>,
    library: List<SongData>,
    fingerprintOf: suspend (SongData) -> String?,
    onProgress: (Int) -> Unit = {},
): List<SongData> {
    val same = sameFile(library)
    val heard = mutableMapOf<Long, IntArray?>()
    return entries.mapIndexedNotNull { i, entry ->
        onProgress(i)
        same(entry)
            ?: lookAlike(entry, library)
            ?: entry.fingerprint?.let(Chromaprint::decode)?.takeIf(::tellsSomething)?.let { wanted ->
                library.filter { entry.durationMs != null && entry.sameLength(it) }
                    .mapNotNull { song ->
                        val own = heard.getOrPut(song.id) { fingerprintOf(song)?.let(Chromaprint::decode) }
                        own?.let { song to Chromaprint.similarity(wanted, it) }
                    }
                    .maxByOrNull { it.second }?.takeIf { it.second >= SAME_SOUND }?.first
            }
    }.distinctBy { it.id }
}

private fun PlaylistEntry.sameLength(song: SongData) = durationMs == null || abs(durationMs - song.duration) <= SAME_LENGTH_MS

/** Finds the song of [library] in the same file: the same path, else the same file name; and as long. */
internal fun sameFile(library: List<SongData>): (PlaylistEntry) -> SongData? {
    val byPath = library.associateBy { it.data }
    val byFile = library.groupBy { it.data.substringAfterLast('/').lowercase() }
    return { entry -> byPath[entry.path]?.takeIf(entry::sameLength) ?: byFile[entry.fileName.lowercase()]?.firstOrNull(entry::sameLength) }
}

internal fun lookAlike(entry: PlaylistEntry, library: List<SongData>): SongData? {
    val query = queryFrom(entry.title, entry.artist, entry.album, entry.durationMs)
    // Without an artist only the title speaks for the song.
    val enough = if (query.artist == null) TITLE_ONLY else MatchScorer.DEFAULT_THRESHOLD
    return library.asSequence()
        .map { it to MetadataCandidate(it.title, it.artist, it.album, durationMs = it.duration.toLong()) }
        // Titles in different scripts say nothing: the sound decides.
        .filterNot { (_, c) -> MatchScorer.titleUnknown(listOf(query), c) }
        .map { (song, c) -> song to MatchScorer.score(query, c) }
        .filter { it.second >= enough }
        .maxByOrNull { it.second }?.first
}
