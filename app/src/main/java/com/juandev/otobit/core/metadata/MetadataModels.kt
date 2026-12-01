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
    val durationMs: Long? = null,
    val coverUrl: String? = null,
    val coverUrlLarge: String? = null,
    /** True once the Cover Art Archive was asked and has no front cover for this release or its group. */
    val coverUnavailable: Boolean = false,
    val source: String = "musicbrainz",
    val ids: MetadataIds = MetadataIds(),
    val score: Double = 0.0,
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
