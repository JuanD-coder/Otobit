package com.juandev.otobit.core.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.juandev.otobit.R
import com.juandev.otobit.presentation.ui.components.ChunkyIconButton
import com.juandev.otobit.presentation.ui.components.bounceClickable

/** Search and Settings, reachable from every library screen. */
class LibraryActions(val onSearch: () -> Unit, val onSettings: () -> Unit)

val LocalLibraryActions = staticCompositionLocalOf { LibraryActions({}, {}) }

/** The search pill and the settings button over every tab. [pillModifier] makes the pill grow into the search field. */
@Composable
fun LibraryTopBar(pillModifier: Modifier = Modifier) {
    val actions = LocalLibraryActions.current
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .weight(1f)
                .then(pillModifier)
                .height(52.dp)
                .clip(CircleShape)
                .background(colors.surfaceContainerHigh)
                .bounceClickable(actions.onSearch)
                .padding(horizontal = 18.dp),
        ) {
            Icon(painterResource(R.drawable.ic_chunky_search), contentDescription = null, tint = colors.onSurfaceVariant)
            Text("Songs, artists, albums, playlists", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
        }
        ChunkyIconButton(onClick = actions.onSettings) { Icon(painterResource(R.drawable.ic_chunky_settings), contentDescription = "Settings") }
    }
}

/** The same two, as buttons for the bar of a detail screen. */
@Composable
fun LibraryActionButtons() {
    val actions = LocalLibraryActions.current
    FilledTonalIconButton(onClick = actions.onSearch) { Icon(painterResource(R.drawable.ic_chunky_search), contentDescription = "Search") }
    FilledTonalIconButton(onClick = actions.onSettings) { Icon(painterResource(R.drawable.ic_chunky_settings), contentDescription = "Settings") }
}
