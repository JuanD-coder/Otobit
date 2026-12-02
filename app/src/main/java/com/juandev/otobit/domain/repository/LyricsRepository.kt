package com.juandev.otobit.domain.repository

import com.juandev.otobit.domain.model.Lyrics
import com.juandev.otobit.domain.model.LyricsCandidate
import com.juandev.otobit.domain.model.SongData

interface LyricsRepository {
    /** Cached lyrics, or looked up online. Null when none exist; IOException when offline. */
    suspend fun lyricsFor(song: SongData): Lyrics?

    /** Lyrics to pick by hand, best first; [durationMs] is the length of the song they are for. IOException when offline. */
    suspend fun search(title: String, artist: String, durationMs: Long?): List<LyricsCandidate>

    /** Stores [candidate] as the lyrics of [songId], replacing any previous choice. */
    suspend fun choose(songId: Long, candidate: LyricsCandidate): Lyrics

    suspend fun setOffset(songId: Long, offsetMs: Long)
}
