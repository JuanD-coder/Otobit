package com.juandev.otobit.domain.model

/** One word (or syllable) of an enhanced-LRC line, sung from [startMs]; [text] keeps its trailing space. */
data class LyricWord(val startMs: Long, val text: String)

/** [words] is empty unless the LRC carried inline `<mm:ss.xx>` word times; their texts add up to [text]. */
data class LyricLine(val timeMs: Long, val text: String, val words: List<LyricWord> = emptyList())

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
    /** How well it fits the song, 0..100; only set in search results. */
    val score: Double = 0.0,
)
