package com.juandev.otobit.presentation.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.juandev.otobit.R

/** Why a place has nothing to show; each one has its own icon and colors. */
enum class StateKind(@DrawableRes val icon: Int) {
    EMPTY(R.drawable.ic_chunky_empty), SEARCH(R.drawable.ic_chunky_search), OFFLINE(R.drawable.ic_chunky_offline), ERROR(R.drawable.ic_chunky_warning)
}

/** The icon of a state on an expressive shape. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StateBadge(kind: StateKind, @DrawableRes icon: Int, size: Int) {
    val colors = MaterialTheme.colorScheme
    val (back, ink) = when (kind) {
        StateKind.ERROR -> colors.errorContainer to colors.onErrorContainer
        StateKind.OFFLINE -> colors.tertiaryContainer to colors.onTertiaryContainer
        else -> colors.secondaryContainer to colors.onSecondaryContainer
    }
    Box(Modifier.size(size.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(back), Alignment.Center) {
        Icon(painterResource(icon), contentDescription = null, tint = ink, modifier = Modifier.size((size * 0.46f).dp))
    }
}

/** A whole place with nothing to show: big icon, what happens, and what can be done about it. */
@Composable
fun StateView(
    title: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    kind: StateKind = StateKind.EMPTY,
    @DrawableRes icon: Int = kind.icon,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp).semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.artworkEnter().padding(bottom = 8.dp)) { StateBadge(kind, icon, 104) }
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        if (detail != null) Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (actionLabel != null) FilledTonalButton(onClick = onAction, modifier = Modifier.padding(top = 8.dp)) { Text(actionLabel) }
    }
}

/** Something is being looked up. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SearchingView(text: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(24.dp).semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        LoadingIndicator(Modifier.size(72.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

/** A part of a screen with nothing to show: a tonal box with the state's icon and a hint. */
@Composable
fun EmptyHint(text: String, modifier: Modifier = Modifier, kind: StateKind = StateKind.EMPTY, @DrawableRes icon: Int = kind.icon) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        StateBadge(kind, icon, 52)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
