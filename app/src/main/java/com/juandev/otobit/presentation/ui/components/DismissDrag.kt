package com.juandev.otobit.presentation.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.juandev.otobit.presentation.screens.player.shouldDismiss
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.max

/**
 * Drag-down-to-close state: the whole content follows the finger ([offset]), shrinks slightly and rounds its corners as
 * [progress] grows. [back] carries the predictive back gesture progress the same way.
 */
class DismissState(
    private val scope: CoroutineScope,
    private val onDismiss: () -> Unit,
    private val slideOut: () -> Boolean,
    private val reduced: Boolean,
) {
    var offset by mutableFloatStateOf(0f)
        private set
    var back by mutableFloatStateOf(0f)
    var height by mutableFloatStateOf(1f)
    private var job: Job? = null

    val progress: Float get() = max((offset / height).coerceIn(0f, 1f), back)

    fun dragBy(dy: Float): Float {
        job?.cancel()
        val next = max(0f, offset + dy)
        val consumed = next - offset
        offset = next
        return consumed
    }

    fun release(velocity: Float) {
        when {
            !shouldDismiss(offset, velocity, height) -> settle(velocity)
            slideOut() -> finish(velocity)
            else -> { onDismiss(); settle(velocity) } // closes something in place (lyrics); the content springs back
        }
    }

    fun settle(velocity: Float = 0f) {
        job?.cancel()
        job = scope.launch {
            animate(offset, 0f, velocity, if (reduced) tween(1) else spring(0.8f, Spring.StiffnessMediumLow)) { v, _ -> offset = v }
        }
    }

    /** Slides the content out, then reports it closed. */
    fun finish(velocity: Float = 0f) {
        if (!slideOut()) { onDismiss(); return }
        job?.cancel()
        job = scope.launch {
            animate(offset, height, velocity, tween(if (reduced) 1 else 180)) { v, _ -> offset = v }
            onDismiss()
        }
    }

    /** Lets a scrolling list hand over its overscroll: only a drag past the list's top moves the player. */
    val connection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
            if (offset > 0f && available.y < 0f) Offset(0f, dragBy(available.y)) else Offset.Zero

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
            if (source == NestedScrollSource.UserInput && available.y > 0f) Offset(0f, dragBy(available.y)) else Offset.Zero

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (offset <= 0f) return Velocity.Zero
            release(available.y)
            return available
        }
    }
}

@Composable
fun rememberDismissState(reduced: Boolean, slideOut: () -> Boolean = { true }, onDismiss: () -> Unit): DismissState {
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(onDismiss)
    val latestSlide by rememberUpdatedState(slideOut)
    return remember(scope, reduced) { DismissState(scope, { latest() }, { latestSlide() }, reduced) }
}

/** Applies the drag, nested-scroll hand-over and the follow-the-finger visuals to a full-screen container. */
fun Modifier.dismissOnDrag(state: DismissState, reduced: Boolean): Modifier = composed {
    val dragState = rememberDraggableState { state.dragBy(it) }
    this
        .onSizeChanged { state.height = it.height.toFloat().coerceAtLeast(1f) }
        .graphicsLayer {
            val p = state.progress
            translationY = state.offset
            if (!reduced) {
                val s = 1f - 0.08f * p
                scaleX = s; scaleY = s
            }
            shape = RoundedCornerShape((32 * p).dp)
            clip = p > 0f
        }
        .nestedScroll(state.connection)
        .draggable(dragState, Orientation.Vertical, onDragStopped = { state.release(it) })
}
