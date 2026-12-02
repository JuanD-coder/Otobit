package com.juandev.otobit.core.player

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.juandev.otobit.core.player.service.ListenTimer
import com.juandev.otobit.domain.model.hoursLabel
import com.juandev.otobit.domain.model.summarizeListening
import com.juandev.otobit.domain.repository.ListeningRepository
import com.juandev.otobit.presentation.FakeListeningRepository
import java.lang.reflect.Proxy
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ListenTimerTest {
    private val heard = LinkedHashMap<Long, Long>()
    private val repository = object : ListeningRepository by FakeListeningRepository() {
        override suspend fun addListening(songId: Long, ms: Long) { heard.merge(songId, ms, Long::plus) }
    }
    private var item: MediaItem? = null
    private var listener: Player.Listener? = null
    private val player = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(Player::class.java)) { _, method, args ->
        when (method.name) {
            "addListener" -> { listener = args[0] as Player.Listener; null }
            "removeListener" -> { listener = null; null }
            "isPlaying" -> false
            "getCurrentMediaItem" -> item
            else -> error("unexpected ${method.name}")
        }
    } as Player
    private val test = TestScope(UnconfinedTestDispatcher())
    private val timer = ListenTimer(repository, test, test) { test.testScheduler.currentTime }
    private fun pass(ms: Long) { test.testScheduler.advanceTimeBy(ms); test.testScheduler.runCurrent() }
    private fun item(id: String) = MediaItem.Builder().setMediaId(id).build()

    @Test fun onlyPlayingTimeCounts_forTheSongThatPlayed() {
        item = item("1")
        timer.attach(player)
        pass(5_000)
        listener!!.onIsPlayingChanged(true); pass(70_000)
        listener!!.onIsPlayingChanged(false); pass(9_000)
        assertEquals(mapOf(1L to 70_000L), heard)
        listener!!.onIsPlayingChanged(true); pass(1_000)
        listener!!.onMediaItemTransition(item("2"), 0); pass(4_000)
        timer.release(); pass(50_000)
        assertEquals(mapOf(1L to 71_000L, 2L to 4_000L), heard)
    }

    @Test fun longPlaybackIsSavedOnTheWay() {
        item = item("1")
        timer.attach(player)
        listener!!.onIsPlayingChanged(true); pass(65_000)
        assertEquals(60_000L, heard[1])
        timer.release()
    }

    @Test fun summary_todayWeekMonthTotal() {
        val today = LocalDate.of(2026, 12, 2)
        val s = summarizeListening(mapOf(today to 1L, today.minusDays(1) to 10L, today.minusDays(6) to 100L, today.minusDays(7) to 1000L), today)
        assertEquals(1L, s.todayMs); assertEquals(111L, s.weekMs); assertEquals(11L, s.monthMs); assertEquals(1111L, s.totalMs)
        assertEquals(7, s.week.size); assertEquals(today, s.week.last().first)
        assertEquals(listOf("0 min", "45 min", "3 h", "3 h 5 min", "120 h"), listOf(0L, 45L, 180L, 185L, 7230L).map { hoursLabel(it * 60_000) })
    }
}
