package com.juandev.otobit.core.player

import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.player.QueueItem

/** The running queue keeps the artwork it was started with: this item (by playlist [index]) must show [artworkUri]. */
data class QueueArtworkUpdate(val index: Int, val songId: Long, val artworkUri: String)

/** Queue entries whose song now has a different cover (an edit while it plays); songs gone or without a cover are skipped. */
fun List<QueueItem>.artworkUpdates(songs: List<SongData>): List<QueueArtworkUpdate> {
    val byId = songs.associateBy { it.id }
    return mapNotNull { item ->
        val uri = byId[item.songId]?.artworkImgUri
        if (uri == null || uri == item.artworkUri) null else QueueArtworkUpdate(item.index, item.songId, uri)
    }
}
