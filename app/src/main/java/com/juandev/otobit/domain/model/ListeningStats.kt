package com.juandev.otobit.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

enum class StatsRange(val label: String) {
    WEEK("7 days"), MONTH("Month"), YEAR("Year"), ALL("All time");

    /** Its first day, or null when it has none. */
    fun start(today: LocalDate): LocalDate? = when (this) {
        WEEK -> today.minusDays(6)
        MONTH -> today.withDayOfMonth(1)
        YEAR -> today.withDayOfYear(1)
        ALL -> null
    }
}

/** Time spent on a song in a day. */
data class Listened(val day: LocalDate, val songId: Long, val ms: Long)

/** One counted play, at an epoch ms. */
data class Play(val songId: Long, val at: Long)

data class ListeningLog(val listened: List<Listened> = emptyList(), val plays: List<Play> = emptyList())

/** [label] goes under the bar (may be empty), [name] says in full what it is. */
data class StatsBar(val label: String, val name: String, val ms: Long)

data class TopSong(val song: SongData, val ms: Long, val plays: Int)

/** An artist, or the album [albumId]. */
data class TopGroup(val name: String, val subtitle: String, val artworkUri: String?, val ms: Long, val plays: Int, val albumId: Long? = null)

data class ListeningStats(
    val totalMs: Long = 0,
    val plays: Int = 0,
    val songs: Int = 0,
    val artists: Int = 0,
    /** A day, over the days of the range that went by since the first time something was heard. */
    val averageMs: Long = 0,
    /** Days in a row with music, up to today or yesterday. */
    val streak: Int = 0,
    val bars: List<StatsBar> = emptyList(),
    val topSongs: List<TopSong> = emptyList(),
    val topArtists: List<TopGroup> = emptyList(),
    val topAlbums: List<TopGroup> = emptyList(),
    /** Plays in each hour of the day. */
    val hours: List<Int> = List(24) { 0 },
) {
    val isEmpty: Boolean get() = totalMs == 0L && plays == 0
    val busiestHour: Int? get() = hours.indices.maxByOrNull { hours[it] }?.takeIf { hours[it] > 0 }
}

private const val TOP = 5

/** [log] may reach further back than [range]; [days] is the time of every day there is. Songs that are gone count, but aren't listed. */
fun buildStats(range: StatsRange, log: ListeningLog, days: Map<LocalDate, Long>, songs: List<SongData>, today: LocalDate, zone: ZoneId): ListeningStats {
    val start = range.start(today)
    val listened = log.listened.filter { start == null || it.day >= start }
    val from = start?.atStartOfDay(zone)?.toInstant()?.toEpochMilli()
    val plays = log.plays.filter { from == null || it.at >= from }

    val msOf = listened.groupingBy { it.songId }.fold(0L) { sum, l -> sum + l.ms }
    val playsOf = plays.groupingBy { it.songId }.eachCount()
    val heard = msOf.keys + playsOf.keys
    val byId = songs.associateBy { it.id }
    val top = heard.mapNotNull { id -> byId[id]?.let { TopSong(it, msOf[id] ?: 0, playsOf[id] ?: 0) } }
        .sortedWith(compareByDescending<TopSong> { it.ms }.thenByDescending { it.plays }.thenBy { it.song.id })
    fun groups(of: List<TopSong>, key: (TopSong) -> Any, group: (List<TopSong>) -> TopGroup) = of.groupBy(key).values.map(group)
        .sortedWith(compareByDescending<TopGroup> { it.ms }.thenByDescending { it.plays }.thenBy { it.name })
    val artists = groups(top.filter { it.song.knownArtist != null }, { it.song.artist }) { g ->
        TopGroup(g[0].song.artist, "", g.firstNotNullOfOrNull { it.song.artworkImgUri }, g.sumOf { it.ms }, g.sumOf { it.plays })
    }
    val albums = groups(top, { it.song.albumId }) { g ->
        TopGroup(pickAlbumTitle(g.map { it.song.album }), g[0].song.artist, g.firstNotNullOfOrNull { it.song.artworkImgUri }, g.sumOf { it.ms }, g.sumOf { it.plays }, g[0].song.albumId)
    }
    val total = listened.sumOf { it.ms }
    val first = listOfNotNull(start, days.keys.minOrNull()).maxOrNull()
    val hours = IntArray(24).also { h -> plays.forEach { h[Instant.ofEpochMilli(it.at).atZone(zone).hour]++ } }
    // The last seven days are always seven; a month or a year only counts from the first time.
    val counted = if (range == StatsRange.WEEK) 7L else first?.let { ChronoUnit.DAYS.between(it, today) + 1 } ?: 0L
    return ListeningStats(
        totalMs = total, plays = plays.size, songs = heard.size, artists = artists.size,
        averageMs = if (counted > 0) total / counted else 0, streak = streak(days, today), bars = bars(range, days, today),
        topSongs = top.take(TOP), topArtists = artists.take(TOP), topAlbums = albums.filter { it.name.isNotBlank() }.take(TOP), hours = hours.toList(),
    )
}

private fun streak(days: Map<LocalDate, Long>, today: LocalDate): Int {
    fun heard(day: LocalDate) = (days[day] ?: 0) > 0
    val last = if (heard(today)) today else today.minusDays(1)
    return generateSequence(last) { it.minusDays(1) }.takeWhile(::heard).count()
}

private fun bars(range: StatsRange, days: Map<LocalDate, Long>, today: LocalDate): List<StatsBar> {
    val en = Locale.ENGLISH
    fun month(m: YearMonth, name: String) = StatsBar(m.month.getDisplayName(TextStyle.NARROW, en), name, days.filterKeys { YearMonth.from(it) == m }.values.sum())
    fun full(m: YearMonth) = m.month.getDisplayName(TextStyle.FULL, en)
    return when (range) {
        StatsRange.WEEK -> (6L downTo 0L).map { today.minusDays(it) }
            .map { StatsBar(it.dayOfWeek.getDisplayName(TextStyle.NARROW, en), it.dayOfWeek.getDisplayName(TextStyle.FULL, en), days[it] ?: 0) }
        StatsRange.MONTH -> YearMonth.from(today).let { m ->
            (1..m.lengthOfMonth()).map { d -> StatsBar(if (d == 1 || d % 5 == 0) "$d" else "", "${full(m)} $d", days[m.atDay(d)] ?: 0) }
        }
        StatsRange.YEAR -> (1..12).map { YearMonth.of(today.year, it) }.map { month(it, full(it)) }
        StatsRange.ALL -> {
            val first = YearMonth.from(days.keys.minOrNull() ?: return emptyList())
            val months = ChronoUnit.MONTHS.between(first, YearMonth.from(today))
            if (months < 12) (0..months).map { first.plusMonths(it) }.map { month(it, "${full(it)} ${it.year}") }
            else (first.year..today.year).map { y -> StatsBar("$y", "$y", days.filterKeys { it.year == y }.values.sum()) }
        }
    }
}
