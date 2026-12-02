package com.juandev.otobit.domain.model

import java.text.Normalizer

/** Fields a user can edit by hand; the names are what [MetadataOverlay.lockedFields] stores. */
enum class MetadataField { TITLE, ARTIST, ALBUM, ALBUM_ARTIST, YEAR, TRACK, DISC, GENRE, COVER, LANGUAGE }

/**
 * Per-song overrides on top of MediaStore. A null field means "no override"; [lockedFields] are the fields
 * edited by hand, which an automatic apply never overwrites.
 */
data class MetadataOverlay(
    val songId: Long,
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val albumArtist: String? = null,
    val year: Int? = null,
    val trackNumber: Int? = null,
    val discNumber: Int? = null,
    val genre: String? = null,
    /** Absolute path of an image inside the app's files dir. */
    val coverPath: String? = null,
    val mbRecordingId: String? = null,
    val mbReleaseId: String? = null,
    val mbArtistId: String? = null,
    val source: String = SOURCE_MANUAL,
    val lockedFields: Set<MetadataField> = emptySet(),
    val updatedAt: Long = 0L,
    /** ISO 639-1 ("ja"). */
    val language: String? = null,
) {
    companion object {
        const val SOURCE_MANUAL = "manual"
    }
}

/**
 * Merges [patch] into this overlay (null = no overlay yet). Non-null patch fields replace the stored ones.
 * A [manual] save also locks every field it sets, so [manual] = false (an automatic apply) skips locked fields.
 * A manual patch must carry only the fields the user changed.
 */
fun MetadataOverlay?.merged(patch: MetadataOverlay, manual: Boolean, now: Long): MetadataOverlay {
    val old = this ?: MetadataOverlay(patch.songId)
    val locked = old.lockedFields
    fun <T> pick(field: MetadataField, current: T?, new: T?): T? =
        if (new == null || (!manual && field in locked)) current else new
    fun setFields() = buildSet {
        fun add(f: MetadataField, v: Any?) { if (v != null) add(f) }
        add(MetadataField.TITLE, patch.title); add(MetadataField.ARTIST, patch.artist)
        add(MetadataField.ALBUM, patch.album); add(MetadataField.ALBUM_ARTIST, patch.albumArtist)
        add(MetadataField.YEAR, patch.year); add(MetadataField.TRACK, patch.trackNumber)
        add(MetadataField.DISC, patch.discNumber); add(MetadataField.GENRE, patch.genre)
        add(MetadataField.COVER, patch.coverPath); add(MetadataField.LANGUAGE, patch.language?.ifBlank { null })
    }
    return old.copy(
        title = pick(MetadataField.TITLE, old.title, patch.title),
        artist = pick(MetadataField.ARTIST, old.artist, patch.artist),
        album = pick(MetadataField.ALBUM, old.album, patch.album),
        albumArtist = pick(MetadataField.ALBUM_ARTIST, old.albumArtist, patch.albumArtist),
        year = pick(MetadataField.YEAR, old.year, patch.year),
        trackNumber = pick(MetadataField.TRACK, old.trackNumber, patch.trackNumber),
        discNumber = pick(MetadataField.DISC, old.discNumber, patch.discNumber),
        genre = pick(MetadataField.GENRE, old.genre, patch.genre),
        coverPath = pick(MetadataField.COVER, old.coverPath, patch.coverPath),
        language = pick(MetadataField.LANGUAGE, old.language, patch.language)?.ifBlank { null }, // "" empties it
        mbRecordingId = patch.mbRecordingId ?: old.mbRecordingId,
        mbReleaseId = patch.mbReleaseId ?: old.mbReleaseId,
        mbArtistId = patch.mbArtistId ?: old.mbArtistId,
        source = if (manual) MetadataOverlay.SOURCE_MANUAL else patch.source,
        lockedFields = if (manual) locked + setFields() else locked,
        updatedAt = now,
    )
}

/** The song as the app shows it: overrides where present, MediaStore values otherwise. */
fun SongData.withOverlay(o: MetadataOverlay?): SongData = if (o == null) this else copy(
    title = o.title ?: title,
    artist = o.artist ?: artist,
    album = o.album ?: album,
    albumArtist = o.albumArtist ?: albumArtist,
    year = o.year ?: year,
    trackNumber = o.trackNumber ?: trackNumber,
    genre = o.genre ?: genre,
    artworkImgUri = o.coverPath ?: artworkImgUri,
)

/** MediaStore TRACK is disc * 1000 + track. Returns (disc, track); a missing part is null. */
fun decodeTrack(raw: Int): Pair<Int?, Int?> = when {
    raw <= 0 -> null to null
    raw >= 1000 -> (raw / 1000).takeIf { it > 0 } to (raw % 1000).takeIf { it > 0 }
    else -> null to raw
}

/** Key of an artist name in artist_profile: NFKC, trimmed, lower-case. */
fun artistKey(name: String): String = Normalizer.normalize(name, Normalizer.Form.NFKC).trim().lowercase()

/** Album name for songs sharing a MediaStore albumId: the name most of them show; a tie keeps the first one. */
fun pickAlbumTitle(titles: List<String>): String =
    titles.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key.orEmpty()

/** Albums of [songs] (already overridden), grouped by albumId; a title tie keeps the files' own name over [overlays]. */
fun buildAlbums(songs: List<SongData>, overlays: Map<Long, MetadataOverlay>): List<Album> =
    songs.groupBy { it.albumId }.map { (albumId, group) ->
        Album(
            id = albumId,
            title = pickAlbumTitle(group.sortedBy { overlays[it.id]?.album != null }.map { it.album }),
            artist = group.minOf { it.artist },
            songCount = group.size,
            artworkUri = group.mapNotNull { it.artworkImgUri }.minOrNull(),
        )
    }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })

/** Artists of [songs] (already overridden), grouped by effective artist name. */
fun buildArtists(songs: List<SongData>): List<Artist> =
    songs.groupBy { it.artist }.map { (name, group) ->
        Artist(name, group.size, group.mapNotNull { it.artworkImgUri }.minOrNull())
    }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
