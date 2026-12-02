package com.juandev.otobit.core.navigation

import com.juandev.otobit.presentation.ui.components.staggerDelayMs
import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenMotionTest {
    @Test fun tabs_are_top_level() {
        listOf(Home::class, AllSongs::class, Albums::class, Artists::class, PlayList::class).forEach { assertEquals(RouteKind.TAB, routeKind(it)) }
    }

    @Test fun drill_down_screens() {
        listOf(SongCollection::class, PlaylistDetail::class, Settings::class, MetadataEditor::class, MonthlyTop::class, Statistics::class).forEach { assertEquals(RouteKind.DRILL, routeKind(it)) }
    }

    @Test fun search_player_and_splash_are_overlays() {
        listOf(Search::class, PlayerNow::class, Splash::class).forEach { assertEquals(RouteKind.OVERLAY, routeKind(it)) }
    }

    @Test fun tab_to_tab_fades_through_and_anything_drill_slides() {
        assertEquals(ScreenMotion.FADE_THROUGH, screenMotion(RouteKind.TAB, RouteKind.TAB))
        assertEquals(ScreenMotion.SHARED_AXIS, screenMotion(RouteKind.TAB, RouteKind.DRILL))
        assertEquals(ScreenMotion.SHARED_AXIS, screenMotion(RouteKind.DRILL, RouteKind.TAB))
        assertEquals(ScreenMotion.SHARED_AXIS, screenMotion(RouteKind.DRILL, RouteKind.DRILL))
    }

    @Test fun overlays_only_fade() {
        assertEquals(ScreenMotion.FADE, screenMotion(RouteKind.TAB, RouteKind.OVERLAY))
        assertEquals(ScreenMotion.FADE, screenMotion(RouteKind.OVERLAY, RouteKind.DRILL))
    }

    @Test fun stagger_is_40ms_per_item_and_capped() {
        assertEquals(0, staggerDelayMs(0))
        assertEquals(80, staggerDelayMs(2))
        assertEquals(240, staggerDelayMs(50))
        assertEquals(0, staggerDelayMs(-3))
    }
}
