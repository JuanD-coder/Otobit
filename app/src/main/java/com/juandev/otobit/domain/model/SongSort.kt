package com.juandev.otobit.domain.model

import java.text.Collator

/** What the song list is ordered by; [descendingFirst] is the way it starts when chosen. */
enum class SongSortBy(val label: String, val descendingFirst: Boolean = false) {
    RECENT("Recently added", true), TITLE("Title"), ARTIST("Artist"), ALBUM("Album"), DURATION("Duration")
}

data class SongSort(val by: SongSortBy = SongSortBy.TITLE, val descending: Boolean = by.descendingFirst) {
    /** Choosing the current order again turns it around. */
    fun choose(next: SongSortBy): SongSort = if (next == by) copy(descending = !descending) else SongSort(next)
}

/** Text compares without case or accents; ties go by title, always A to Z. */
fun sortSongs(songs: List<SongData>, sort: SongSort): List<SongData> {
    val text = Collator.getInstance().apply { strength = Collator.PRIMARY }
    // One key per song and text: comparing the texts themselves is slow in a big library.
    fun by(value: (SongData) -> String): Comparator<SongData> {
        val keys = songs.associate { it.id to text.getCollationKey(value(it)) }
        return compareBy { keys.getValue(it.id) }
    }
    val title = by { it.title }
    val main: Comparator<SongData> = when (sort.by) {
        SongSortBy.RECENT -> compareBy { it.dateAddedSec }
        SongSortBy.TITLE -> title
        SongSortBy.ARTIST -> by { it.artist }
        SongSortBy.ALBUM -> by { it.album }
        SongSortBy.DURATION -> compareBy { it.duration }
    }
    return songs.sortedWith((if (sort.descending) main.reversed() else main).then(title))
}
