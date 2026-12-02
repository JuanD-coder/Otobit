package com.juandev.otobit.presentation.screens.player

import com.juandev.otobit.domain.player.RepeatMode
import com.juandev.otobit.domain.player.QueueItem
import com.juandev.otobit.domain.model.SongData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerLogicTest {
    // Dismiss decision: past a quarter of the height, or a downward fling, closes; otherwise springs back.
    @Test fun dismissPastQuarterOfHeight() {
        assertTrue(shouldDismiss(offsetPx = 260f, velocityPx = 0f, heightPx = 1000f))
        assertFalse(shouldDismiss(offsetPx = 240f, velocityPx = 0f, heightPx = 1000f))
    }

    @Test fun dismissOnDownwardFling() {
        assertTrue(shouldDismiss(offsetPx = 40f, velocityPx = 2500f, heightPx = 1000f))
        assertFalse(shouldDismiss(offsetPx = 40f, velocityPx = -2500f, heightPx = 1000f))
        assertFalse(shouldDismiss(offsetPx = 0f, velocityPx = 2500f, heightPx = 1000f))
    }

    // Carousel: the current page is full size, neighbors shrink to 0.8 and dim, never past one page away.
    @Test fun carouselCurrentPageIsFull() {
        assertEquals(CarouselLook(1f, 1f), carouselLook(0f))
    }

    @Test fun carouselNeighborIsSmallerAndDimmer() {
        val left = carouselLook(-1f)
        assertEquals(0.8f, left.scale, 1e-4f)
        assertTrue(left.alpha < 0.6f)
        assertEquals(left, carouselLook(1f))
    }

    @Test fun carouselInterpolatesAndClamps() {
        val half = carouselLook(0.5f)
        assertTrue(half.scale in 0.8f..1f && half.alpha in carouselLook(1f).alpha..1f)
        assertEquals(carouselLook(1f), carouselLook(3f))
    }

    // Sleep timer pill label: minutes left rounded up, null when off or expired.
    @Test fun sleepLabelRoundsUp() {
        assertEquals("15m", sleepRemainingLabel(endsAtMs = 15 * 60_000L, nowMs = 0L))
        assertEquals("1m", sleepRemainingLabel(endsAtMs = 1_000L, nowMs = 0L))
        assertEquals("2m", sleepRemainingLabel(endsAtMs = 61_000L, nowMs = 0L))
    }

    @Test fun sleepLabelNullWhenOffOrExpired() {
        assertNull(sleepRemainingLabel(null, 0L))
        assertNull(sleepRemainingLabel(endsAtMs = 5L, nowMs = 5L))
    }

    // Go to album / artist from the player menu.
    @Test fun menuTargetsFromSong() {
        val song = SongData(1, "Yume", "Artist", "", "", 0, "", null, album = "Album", albumId = 7L)
        val targets = songMenuTargets(song)
        assertEquals(7L, targets.albumId)
        assertEquals("Album", targets.albumTitle)
        assertEquals("Artist", targets.artist)
    }

    @Test fun menuTargetsMissingWhenUnknown() {
        val song = SongData(1, "Yume", "<unknown>", "", "", 0, "", null)
        val targets = songMenuTargets(song)
        assertNull(targets.albumId)
        assertNull(targets.artist)
    }

    private fun item(index: Int) = QueueItem(index, index.toLong(), "t$index", "a", null)

    @Test fun nextUp_followsThePlayOrder() {
        val queue = listOf(item(2), item(0), item(1)) // shuffled: the play order is not the index order
        assertEquals(item(1), nextUp(queue, 0, RepeatMode.OFF))
    }

    @Test fun nextUp_afterTheLastSong_dependsOnRepeat() {
        val queue = listOf(item(0), item(1))
        assertNull(nextUp(queue, 1, RepeatMode.OFF))
        assertEquals(item(0), nextUp(queue, 1, RepeatMode.ALL))
        assertEquals(item(1), nextUp(queue, 1, RepeatMode.ONE)) // it plays again
    }

    @Test fun nextUp_withoutACurrentSong_isNothing() {
        assertNull(nextUp(emptyList(), -1, RepeatMode.ALL))
        assertNull(nextUp(listOf(item(0)), 7, RepeatMode.ALL))
    }
}
