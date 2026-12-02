package com.juandev.otobit.core.navigation

import kotlin.reflect.KClass

/** How a destination relates to the others: bottom-bar tab, drill-down detail, or a full-screen overlay. */
enum class RouteKind { TAB, DRILL, OVERLAY }

/** Fade-through between tabs, shared-axis X for drill-downs, plain fade around overlays (player, search, splash). */
enum class ScreenMotion { FADE_THROUGH, SHARED_AXIS, FADE }

fun routeKind(route: KClass<*>?): RouteKind = when (route) {
    Home::class, AllSongs::class, Albums::class, Artists::class, PlayList::class -> RouteKind.TAB
    SongCollection::class, PlaylistDetail::class, Settings::class, MetadataEditor::class, MonthlyTop::class, Statistics::class -> RouteKind.DRILL
    else -> RouteKind.OVERLAY
}

fun screenMotion(from: RouteKind, to: RouteKind): ScreenMotion = when {
    from == RouteKind.OVERLAY || to == RouteKind.OVERLAY -> ScreenMotion.FADE
    from == RouteKind.TAB && to == RouteKind.TAB -> ScreenMotion.FADE_THROUGH
    else -> ScreenMotion.SHARED_AXIS
}
