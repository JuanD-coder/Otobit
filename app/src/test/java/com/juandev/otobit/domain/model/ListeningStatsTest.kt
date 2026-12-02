package com.juandev.otobit.domain.model

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningStatsTest {
    private val today = LocalDate.of(2026, 12, 2) // a Wednesday
    private fun song(id: Long, title: String, artist: String, albumId: Long) =
        SongData(id, title, artist, "", "/m/$id.mp3", 60_000, "", "cover$id", album = "Album $albumId", albumId = albumId)
    private val songs = listOf(song(1, "A", "Lamp", 10), song(2, "B", "Lamp", 10), song(3, "C", "Ado", 11))
    private fun at(day: LocalDate, hour: Int) = LocalDateTime.of(day, java.time.LocalTime.of(hour, 30)).toInstant(ZoneOffset.UTC).toEpochMilli()
    private val log = ListeningLog(
        listOf(Listened(today, 1, 600_000), Listened(today, 3, 900_000), Listened(today.minusDays(1), 2, 300_000), Listened(today.minusDays(1), 99, 60_000), Listened(today.minusDays(3), 99, 60_000)),
        listOf(Play(1, at(today, 21)), Play(1, at(today, 21)), Play(3, at(today, 9)), Play(2, at(today.minusDays(1), 21))),
    )
    private val days = mapOf(today to 1_500_000L, today.minusDays(1) to 360_000L, today.minusDays(3) to 60_000L)
    private fun stats(range: StatsRange, log: ListeningLog = this.log, days: Map<LocalDate, Long> = this.days) =
        buildStats(range, log, days, songs, today, ZoneOffset.UTC)

    @Test fun rangesStart_whereTheySay() {
        assertEquals(LocalDate.of(2026, 11, 26), StatsRange.WEEK.start(today))
        assertEquals(LocalDate.of(2026, 12, 1), StatsRange.MONTH.start(today))
        assertEquals(LocalDate.of(2026, 1, 1), StatsRange.YEAR.start(today))
        assertNull(StatsRange.ALL.start(today))
    }

    @Test fun totals_countWhatIsInTheRange_alsoOfSongsThatAreGone() {
        val s = stats(StatsRange.WEEK)
        assertEquals(1_920_000L, s.totalMs)
        assertEquals(4, s.plays)
        assertEquals(4, s.songs)
        assertEquals(2, s.artists)
        assertEquals(1_920_000L / 7, s.averageMs)
        assertEquals(1_860_000L, stats(StatsRange.MONTH).totalMs) // the 1st and the 2nd
    }

    @Test fun topLists_goByTime_thenPlays() {
        val s = stats(StatsRange.WEEK)
        assertEquals(listOf(3L, 1L, 2L), s.topSongs.map { it.song.id })
        assertEquals(listOf(1, 2, 1), s.topSongs.map { it.plays })
        assertEquals(listOf("Ado" to 900_000L, "Lamp" to 900_000L), s.topArtists.map { it.name to it.ms }.sortedBy { it.first })
        assertEquals("Lamp", s.topArtists.first().name) // the same time, more plays
        assertEquals(listOf("Album 10", "Album 11"), s.topAlbums.map { it.name })
        assertEquals(10L, s.topAlbums.first().albumId)
    }

    @Test fun bars_coverTheWholeRange() {
        val week = stats(StatsRange.WEEK).bars
        assertEquals(7, week.size); assertEquals(1_500_000L, week.last().ms); assertEquals("Wednesday", week.last().name)
        val month = stats(StatsRange.MONTH).bars
        assertEquals(31, month.size); assertEquals(1_500_000L, month[1].ms); assertEquals("December 2", month[1].name)
        val year = stats(StatsRange.YEAR).bars
        assertEquals(12, year.size); assertEquals(1_860_000L, year[11].ms); assertEquals(60_000L, year[10].ms)
    }

    @Test fun allTime_isInMonths_andInYearsWhenTheyAreMany() {
        val months = stats(StatsRange.ALL).bars
        assertEquals(listOf("November 2026", "December 2026"), months.map { it.name })
        val years = stats(StatsRange.ALL, days = days + (LocalDate.of(2024, 5, 1) to 7L)).bars
        assertEquals(listOf("2024", "2025", "2026"), years.map { it.name })
        assertEquals(listOf(7L, 0L, 1_920_000L), years.map { it.ms })
    }

    @Test fun streak_isOfDaysInARow_andTodayMayStillCome() {
        assertEquals(2, stats(StatsRange.WEEK).streak)
        assertEquals(1, stats(StatsRange.WEEK, days = mapOf(today.minusDays(1) to 5L)).streak)
        assertEquals(0, stats(StatsRange.WEEK, days = mapOf(today.minusDays(2) to 5L)).streak)
    }

    @Test fun hours_areLocal_andTheBusiestIsSaid() {
        val s = stats(StatsRange.WEEK)
        assertEquals(24, s.hours.size); assertEquals(3, s.hours[21]); assertEquals(1, s.hours[9]); assertEquals(21, s.busiestHour)
    }

    @Test fun anArtistNobodyKnows_isNotAnArtist() {
        val s = buildStats(StatsRange.ALL, log, days, listOf(song(1, "A", "<unknown>", 10), song(3, "C", "Ado", 11)), today, ZoneOffset.UTC)
        assertEquals(1, s.artists); assertEquals(listOf("Ado"), s.topArtists.map { it.name })
        assertEquals(listOf(3L, 1L), s.topSongs.map { it.song.id })
    }

    @Test fun nothingHeard_isEmpty() {
        val s = buildStats(StatsRange.ALL, ListeningLog(), emptyMap(), songs, today, ZoneOffset.UTC)
        assertTrue(s.isEmpty); assertEquals(0L, s.averageMs); assertNull(s.busiestHour); assertEquals(0, s.streak)
    }
}
