package com.juandev.otobit.core.metadata

/** What the user already knows about a song; the input of a metadata search. */
data class MetadataQuery(
    val title: String,
    val artist: String? = null,
    val album: String? = null,
    val durationMs: Long? = null,
)

data class MetadataIds(
    val recording: String? = null,
    val release: String? = null,
    val releaseGroup: String? = null,
    val artist: String? = null,
    /** Deezer ids, used by the enrichment lookup. */
    val deezerTrack: Long? = null,
    val deezerAlbum: Long? = null,
    val spotifyTrack: String? = null,
)

/** One possible set of tags for a song, from one source. [score] is 0..100 against the query. */
data class MetadataCandidate(
    val title: String,
    val artist: String,
    val album: String = "",
    val albumArtist: String? = null,
    val year: Int? = null,
    val trackNumber: Int? = null,
    val discNumber: Int? = null,
    val genre: String? = null,
    /** Extras filled by enrichment. The overlay has no column for them, so they are display-only. */
    val totalTracks: Int? = null,
    val totalDiscs: Int? = null,
    val label: String? = null,
    /** "Album", "Single", "EP"... */
    val releaseType: String? = null,
    /** True once the full release lookup succeeded for this candidate. */
    val enriched: Boolean = false,
    val durationMs: Long? = null,
    val coverUrl: String? = null,
    val coverUrlLarge: String? = null,
    /** True once the Cover Art Archive was asked and has no front cover for this release or its group. */
    val coverUnavailable: Boolean = false,
    val source: String = "musicbrainz",
    val ids: MetadataIds = MetadataIds(),
    val score: Double = 0.0,
    /** ISO 639-1. */
    val language: String? = null,
    /** The same title and artist in another script (romaji), only to compare: never shown or saved. */
    val altTitle: String? = null,
    val altArtist: String? = null,
)

/** MusicBrainz search result, already flattened out of the wire format. */
data class MbRecording(
    val id: String,
    val title: String,
    val lengthMs: Long?,
    val artist: String,
    val artistId: String?,
    val firstReleaseDate: String?,
    val releases: List<MbRelease>,
    val isrcs: List<String>,
    /** Tag names, most voted first. */
    val tags: List<String>,
)

data class MbRelease(
    val id: String,
    val title: String,
    val date: String?,
    val country: String?,
    val status: String?,
    val trackCount: Int?,
    val trackNumber: Int?,
    val discNumber: Int?,
    val releaseGroupId: String?,
    val primaryType: String?,
    val secondaryTypes: List<String>,
)

/** MusicBrainz `release/{id}?inc=recordings+artist-credits+genres+labels+release-groups`, flattened. */
data class MbReleaseDetail(
    val id: String,
    val date: String?,
    /** The release artist credit, joined with its join phrases. */
    val artist: String?,
    val label: String?,
    val primaryType: String?,
    val groupFirstReleaseDate: String?,
    /** Genre names, most voted first. */
    val genres: List<String>,
    val groupGenres: List<String>,
    /** The release artist's own genres: the last resort. */
    val artistGenres: List<String> = emptyList(),
    val media: List<MbMedium>,
    /** Of its track list, ISO 639-3 ("jpn"). */
    val language: String? = null,
)

data class MbMedium(val position: Int, val trackCount: Int, val tracks: List<MbMediumTrack>)

data class MbMediumTrack(val position: Int, val recordingId: String?)

/** Deezer `track/{id}`. */
data class DzTrackDetail(val id: Long, val discNumber: Int?, val trackPosition: Int?, val releaseDate: String?, val isrc: String?)

/** Deezer `album/{id}`. */
data class DzAlbumDetail(
    val genres: List<String>,
    val releaseDate: String?,
    val label: String?,
    val recordType: String?,
    val artist: String?,
    val trackCount: Int?,
)
