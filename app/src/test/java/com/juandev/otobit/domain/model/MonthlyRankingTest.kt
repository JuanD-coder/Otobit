package com.juandev.otobit.domain.model

import com.juandev.otobit.presentation.song
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

class MonthlyRankingTest {
    private fun plays(vararg idsAndPlays: Pair<Long, Int>) = idsAndPlays.map { (id, n) -> MonthlyPlay(song(id), n) }

    @Test fun movement_newUpDownSame() {
        assertEquals(RankMovement.New, movementOf(rank = 1, previousRank = null))
        assertEquals(RankMovement.Up(3), movementOf(rank = 1, previousRank = 4))
        assertEquals(RankMovement.Down(2), movementOf(rank = 5, previousRank = 3))
        assertEquals(RankMovement.Same, movementOf(rank = 2, previousRank = 2))
    }

    @Test fun rankMonth_numbersFromOne_andComparesWithPreviousRanks() {
        val ranked = rankMonth(
            current = plays(3L to 9, 1L to 5, 2L to 5, 4L to 1),
            previous = plays(1L to 8, 2L to 6, 3L to 2),
        )
        assertEquals(listOf(1, 2, 3, 4), ranked.map { it.rank })
        assertEquals(listOf(3L, 1L, 2L, 4L), ranked.map { it.song.id })
        assertEquals(listOf(9, 5, 5, 1), ranked.map { it.plays })
        // song 3 was 3rd -> 1st, song 1 was 1st -> 2nd, song 2 was 2nd -> 3rd, song 4 is new
        assertEquals(listOf(RankMovement.Up(2), RankMovement.Down(1), RankMovement.Down(1), RankMovement.New), ranked.map { it.movement })
    }

    @Test fun rankMonth_tiesKeepTheGivenOrderWithDistinctRanks() {
        val ranked = rankMonth(plays(7L to 2, 5L to 2, 6L to 2), previous = emptyList())
        assertEquals(listOf(7L, 5L, 6L), ranked.map { it.song.id })
        assertEquals(listOf(1, 2, 3), ranked.map { it.rank })
    }

    @Test fun rankMonth_emptyPreviousMonth_everythingIsNew_andEmptyCurrentIsEmpty() {
        assertEquals(listOf(RankMovement.New, RankMovement.New), rankMonth(plays(1L to 3, 2L to 1), emptyList()).map { it.movement })
        assertEquals(emptyList<RankedSong>(), rankMonth(emptyList(), plays(1L to 3)))
    }

    @Test fun monthBounds_followTheTimeZone_andCrossTheYear() {
        val utc = ZoneId.of("UTC")
        val (start, end) = monthBounds(YearMonth.of(2026, 12), utc)
        assertEquals(Instant.parse("2026-12-01T00:00:00Z").toEpochMilli(), start)
        assertEquals(Instant.parse("2027-01-01T00:00:00Z").toEpochMilli(), end)

        // Tokyo midnight is 15:00 UTC the day before: the month starts earlier in absolute time.
        val tokyo = monthBounds(YearMonth.of(2027, 1), ZoneId.of("Asia/Tokyo"))
        assertEquals(Instant.parse("2026-12-31T15:00:00Z").toEpochMilli(), tokyo.first)
        assertEquals(Instant.parse("2027-01-31T15:00:00Z").toEpochMilli(), tokyo.second)
    }
}
