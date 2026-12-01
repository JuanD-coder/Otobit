package com.juandev.otobit.domain.model

import java.time.YearMonth
import java.time.ZoneId

/** A song with its play count in one month. */
data class MonthlyPlay(val song: SongData, val plays: Int)

/** How a song's position changed against the previous month. */
sealed interface RankMovement {
    data object New : RankMovement
    data object Same : RankMovement
    data class Up(val places: Int) : RankMovement
    data class Down(val places: Int) : RankMovement
}

data class RankedSong(val rank: Int, val song: SongData, val plays: Int, val movement: RankMovement)

fun movementOf(rank: Int, previousRank: Int?): RankMovement = when {
    previousRank == null -> RankMovement.New
    previousRank > rank -> RankMovement.Up(previousRank - rank)
    previousRank < rank -> RankMovement.Down(rank - previousRank)
    else -> RankMovement.Same
}

/**
 * Numbers [current] (already ordered: plays, then latest play, so ties keep a stable order) from 1 and compares each
 * song with its position in [previous]; a song missing from [previous] is new.
 */
fun rankMonth(current: List<MonthlyPlay>, previous: List<MonthlyPlay>): List<RankedSong> {
    val previousRanks = previous.mapIndexed { i, p -> p.song.id to i + 1 }.toMap()
    return current.mapIndexed { i, p -> RankedSong(i + 1, p.song, p.plays, movementOf(i + 1, previousRanks[p.song.id])) }
}

/** [start, end) of [month] in epoch milliseconds, with month boundaries at local midnight of [zone]. */
fun monthBounds(month: YearMonth, zone: ZoneId): Pair<Long, Long> =
    month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() to
        month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
