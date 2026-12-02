package com.juandev.otobit.presentation.ui.components

import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp

/**
 * Otobit's own bottom sheet. Built on ModalBottomSheet for gestures and accessibility, but restyled.
 * [heightFraction] caps the sheet at that share of the screen height (null = platform default).
 * With [expandable] it instead opens at exactly that share and grows to full height when the content is dragged up
 * (or the handle is tapped); dragging down at the top of the content shrinks it back, and once more dismisses it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OtobitSheet(
    onDismissRequest: () -> Unit,
    heightFraction: Float? = null,
    expandable: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    var full by remember { mutableStateOf(false) }
    val fraction by animateFloatAsState(if (full) 1f else heightFraction ?: 1f, animationSpec = if (rememberReducedMotion()) snap() else spring(), label = "sheetHeight")
    val expandOnDrag = remember {
        object : NestedScrollConnection {
            private var collapsedByThisDrag = false
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < 0f && !full) { full = true; return Offset(0f, available.y) }
                return Offset.Zero
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y > 0f && full && source == NestedScrollSource.UserInput) { full = false; collapsedByThisDrag = true; return Offset(0f, available.y) }
                return Offset.Zero
            }
            // The shrinking drag must not also hand its fling to the sheet, which would dismiss it.
            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                val mine = collapsedByThisDrag
                collapsedByThisDrag = false
                return if (mine) available else Velocity.Zero
            }
        }
    }
    // Handle and header don't scroll by themselves: this turns their drags into the same nested scroll the list sends.
    val expandFromHeader = Modifier.nestedScroll(expandOnDrag).scrollable(rememberScrollableState { 0f }, Orientation.Vertical)
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        dragHandle = {
            Box(
                Modifier
                    .then(if (expandable) expandFromHeader.clickable(onClickLabel = if (full) "Collapse" else "Expand") { full = !full } else Modifier)
                    .padding(vertical = 12.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f), CircleShape),
            )
        },
    ) {
        val sizing = when {
            heightFraction == null -> Modifier
            expandable -> Modifier.fillMaxHeight(fraction).then(expandFromHeader)
            else -> Modifier.heightIn(max = screenHeight * heightFraction)
        }
        Column(Modifier.fillMaxWidth().then(sizing), content = content)
    }
}
