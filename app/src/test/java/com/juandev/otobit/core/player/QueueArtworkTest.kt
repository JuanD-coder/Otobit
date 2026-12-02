package com.juandev.otobit.core.player

import com.juandev.otobit.domain.player.QueueItem
import com.juandev.otobit.presentation.song
import org.junit.Assert.assertEquals
import org.junit.Test

class QueueArtworkTest {
    private fun item(index: Int, songId: Long, art: String?) = QueueItem(index, songId, "t", "a", art)

    @Test
    fun changedCover_isReportedByPlaylistIndex() {
        val queue = listOf(item(2, 1, "old"), item(0, 2, "same"))
        val songs = listOf(song(1).copy(artworkImgUri = "new"), song(2).copy(artworkImgUri = "same"))
        assertEquals(listOf(QueueArtworkUpdate(2, 1, "new")), queue.artworkUpdates(songs))
    }

    @Test
    fun songGoneOrWithoutCover_isLeftAlone() {
        val queue = listOf(item(0, 1, "old"), item(1, 2, "old"))
        val songs = listOf(song(2).copy(artworkImgUri = null))
        assertEquals(emptyList<QueueArtworkUpdate>(), queue.artworkUpdates(songs))
    }
}
