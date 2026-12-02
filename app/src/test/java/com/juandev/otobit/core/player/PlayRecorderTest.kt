package com.juandev.otobit.core.player

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.juandev.otobit.core.player.service.PlayRecorder
import com.juandev.otobit.domain.repository.ListeningRepository
import com.juandev.otobit.presentation.FakeListeningRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.lang.reflect.Proxy

@OptIn(ExperimentalCoroutinesApi::class)
class PlayRecorderTest {

    private val plays = mutableListOf<Long>()
    private val repository = object : ListeningRepository by FakeListeningRepository() {
        override suspend fun recordPlay(songId: Long) { plays += songId }
    }

    /** Only what the recorder reads from a player. */
    private var item: MediaItem? = null
    private var playing = false
    private var duration = C.TIME_UNSET
    private var listener: Player.Listener? = null
    private val player = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(Player::class.java)) { _, method, args ->
        when (method.name) {
            "addListener" -> { listener = args[0] as Player.Listener; null }
            "removeListener" -> { listener = null; null }
            "isPlaying" -> playing
            "getDuration" -> duration
            "getCurrentMediaItem" -> item
            else -> error("unexpected ${method.name}")
        }
    } as Player

    private val test = TestScope(UnconfinedTestDispatcher())
    private val recorder = PlayRecorder(repository, test, test) { test.testScheduler.currentTime + 1 }

    private fun start(id: String?, durationMs: Long = 200_000) {
        item = MediaItem.Builder().apply { if (id != null) setMediaId(id) }.build()
        duration = durationMs
        playing = true
        recorder.attach(player)
    }

    private fun pass(ms: Long) { test.advanceTimeBy(ms); test.runCurrent() }
    private fun setPlaying(value: Boolean) { playing = value; listener!!.onIsPlayingChanged(value) }
    private fun next(id: String, durationMs: Long = 200_000) {
        item = MediaItem.Builder().setMediaId(id).build(); duration = durationMs
        listener!!.onMediaItemTransition(item, Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
    }

    @Test fun countsOnce_after30SecondsOfPlaying() {
        start("1")
        pass(29_999); assertEquals(emptyList<Long>(), plays)
        pass(1); assertEquals(listOf(1L), plays)
        pass(300_000); setPlaying(false); setPlaying(true); pass(60_000)
        assertEquals(listOf(1L), plays)
    }

    @Test fun aShortSong_countsAtHalf() {
        start("1", durationMs = 20_000)
        pass(9_999); assertEquals(emptyList<Long>(), plays)
        pass(1); assertEquals(listOf(1L), plays)
    }

    @Test fun pausedTimeDoesNotCount() {
        start("1")
        pass(20_000); setPlaying(false); pass(60_000)
        assertEquals(emptyList<Long>(), plays)
        setPlaying(true); pass(9_999); assertEquals(emptyList<Long>(), plays)
        pass(1); assertEquals(listOf(1L), plays)
    }

    @Test fun attachedWhilePaused_waitsForPlay() {
        item = MediaItem.Builder().setMediaId("1").build(); duration = 200_000
        recorder.attach(player)
        pass(60_000); assertEquals(emptyList<Long>(), plays)
        setPlaying(true); pass(30_000); assertEquals(listOf(1L), plays)
    }

    @Test fun aNewItem_orARepeat_startsFromZero_andCountsAgain() {
        start("1")
        pass(20_000); setPlaying(false); setPlaying(true); next("2"); pass(29_999)
        assertEquals(emptyList<Long>(), plays)
        pass(1); next("2"); pass(30_000)
        assertEquals(listOf(2L, 2L), plays)
    }

    @Test fun theDuration_learnedLater_movesTheThreshold() {
        start("1", durationMs = C.TIME_UNSET)
        pass(5_000); duration = 20_000
        listener!!.onPlaybackStateChanged(Player.STATE_READY)
        pass(5_000); assertEquals(listOf(1L), plays)
    }

    @Test fun release_stopsCounting_andDetaches() {
        start("1")
        pass(10_000); recorder.release(); pass(60_000)
        assertEquals(emptyList<Long>(), plays)
        assertNull(listener)
    }

    @Test fun anItemThatIsNotALibrarySong_isIgnored() {
        start("not-a-number")
        pass(60_000)
        assertEquals(emptyList<Long>(), plays)
    }
}
