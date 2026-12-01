package com.juandev.otobit.domain.model

data class LyricLine(val timeMs: Long, val text: String)

/** Lyrics of one song: [synced] lines when available, otherwise [plain] text. */
data class Lyrics(
    val songId: Long,
    val synced: List<LyricLine>,
    val plain: String?,
    val source: String,
    /** Added to the playback position when matching lines; positive shows lines earlier. */
    val offsetMs: Long = 0L,
) {
    val isSynced: Boolean get() = synced.isNotEmpty()
}

/** A lyrics result offered by the provider, for automatic matching and manual search. */
data class LyricsCandidate(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationSec: Double,
    val syncedLrc: String?,
    val plain: String?,
    val instrumental: Boolean,
)
