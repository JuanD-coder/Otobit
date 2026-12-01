package com.juandev.otobit.core.components

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val BottomBarHeight = 64.dp
val BottomBarMargin = 8.dp
val FloatingSideMargin = 16.dp
val MiniPlayerHeight = 72.dp
val MiniPlayerGap = 8.dp
val ChromeContentGap = 12.dp

/**
 * Space scrolling content must leave at the bottom so its last row clears the floating bar, the floating mini player
 * and the system navigation bar. Provided by MainActivity; with no chrome it is just the system inset.
 */
val LocalBottomChromePadding = compositionLocalOf { 0.dp }

fun bottomChromePadding(barVisible: Boolean, miniVisible: Boolean, systemInset: Dp): Dp {
    if (!barVisible && !miniVisible) return systemInset
    var total = systemInset + BottomBarMargin
    if (barVisible) total += BottomBarHeight
    if (miniVisible) total += (if (barVisible) MiniPlayerGap else 0.dp) + MiniPlayerHeight
    return total + ChromeContentGap
}

fun indicatorSlotWidth(count: Int, totalWidth: Dp): Dp = totalWidth / count

/** Left edge of the selection capsule for the item at [index]. */
fun indicatorOffset(index: Int, count: Int, totalWidth: Dp): Dp = indicatorSlotWidth(count, totalWidth) * index
