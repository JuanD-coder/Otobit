package com.juandev.otobit.presentation.ui.components

enum class SwipeSkip { None, Next, Previous }

/** Horizontal drag total (px) -> skip decision: left past [threshold] is next, right is previous. */
fun swipeSkip(totalDragX: Float, threshold: Float): SwipeSkip = when {
    totalDragX <= -threshold -> SwipeSkip.Next
    totalDragX >= threshold -> SwipeSkip.Previous
    else -> SwipeSkip.None
}
