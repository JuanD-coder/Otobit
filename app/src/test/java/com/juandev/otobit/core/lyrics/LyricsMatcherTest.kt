package com.juandev.otobit.core.lyrics

import com.juandev.otobit.domain.model.LyricsCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LyricsMatcherTest {

    private fun candidate(id: Long, duration: Double, synced: Boolean = true, plain: Boolean = true, instrumental: Boolean = false) =
        LyricsCandidate(id, "t", "a", "al", duration, if (synced) "[00:01.00] x" else null, if (plain) "x" else null, instrumental)

    @Test
    fun prefersSyncedWithinTolerance_thenClosestDuration() {
        val picked = pickBestCandidate(
            listOf(candidate(1, 200.0, synced = false), candidate(2, 202.5), candidate(3, 201.0), candidate(4, 230.0)),
            durationSec = 200.4,
        )
        assertEquals(3L, picked?.id)
    }

    @Test
    fun fallsBackToPlainWhenNoSyncedMatches() {
        assertEquals(1L, pickBestCandidate(listOf(candidate(1, 200.0, synced = false), candidate(2, 260.0)), 200.0)?.id)
    }

    @Test
    fun rejectsInstrumentalsEmptyResultsAndOtherDurations() {
        assertNull(
            pickBestCandidate(
                listOf(candidate(1, 200.0, instrumental = true), candidate(2, 200.0, synced = false, plain = false), candidate(3, 210.0)),
                durationSec = 200.0,
            )
        )
    }
}
