package com.juandev.otobit.core.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.juandev.otobit.core.navigation.NavItemList
import com.juandev.otobit.core.navigation.RouteDestination
import com.juandev.otobit.domain.model.NavItem
import com.juandev.otobit.presentation.ui.components.ToggleGlyph
import com.juandev.otobit.presentation.ui.components.pressBounce
import com.juandev.otobit.presentation.ui.components.rememberReducedMotion
import androidx.compose.animation.core.snap

/**
 * Floating iOS-style pill: translucent tinted surface (no real backdrop blur: Compose has no cheap blur-behind, so a
 * translucent tint + soft top highlight stands in), hairline outline, soft shadow, and a capsule that slides between tabs.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun NavigationBarComponent(
    navItemList: List<NavItem>,
    currentRoute: RouteDestination?,
    onItemSelected: (RouteDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val reduced = rememberReducedMotion()
    val selectedIndex = navItemList.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)
    Surface(
        color = colors.surfaceContainer.copy(alpha = 0.92f),
        shape = CircleShape,
        border = BorderStroke(0.5.dp, colors.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = FloatingSideMargin)
            .height(BottomBarHeight)
            .shadow(14.dp, CircleShape, ambientColor = colors.scrim, spotColor = colors.scrim),
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(colors.surfaceBright.copy(alpha = 0.35f), Color.Transparent)))
                .padding(horizontal = 4.dp, vertical = 4.dp)
        ) {
            val slot = indicatorSlotWidth(navItemList.size, maxWidth)
            val x by animateDpAsState(
                indicatorOffset(selectedIndex, navItemList.size, maxWidth),
                animationSpec = if (reduced) snap() else MaterialTheme.motionScheme.defaultSpatialSpec(),
                label = "navIndicator",
            )
            Box(
                Modifier
                    .offset(x = x)
                    .width(slot)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(colors.primary.copy(alpha = 0.16f))
            )
            Row(Modifier.fillMaxSize()) {
                navItemList.forEach { item ->
                    val selected = item.route == currentRoute
                    val source = remember { MutableInteractionSource() }
                    val tint = if (selected) colors.primary else colors.onSurfaceVariant
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .pressBounce(source)
                            .clip(CircleShape)
                            .selectable(
                                selected = selected,
                                interactionSource = source,
                                indication = null,
                                role = Role.Tab,
                                onClick = { onItemSelected(item.route) },
                            ),
                    ) {
                        // Selected tab swaps to the filled glyph and pops.
                        ToggleGlyph(
                            icon = if (selected) item.iconSelected else item.icon,
                            active = selected,
                            contentDescription = null,
                            tint = tint,
                        )
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = tint,
                            maxLines = 1,
                            overflow = TextOverflow.Clip,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun NavigationBar(navController: NavHostController, currentNavItemRoute: RouteDestination?, modifier: Modifier = Modifier) {
    if (NavItemList.navItemList.isNotEmpty()) {
        NavigationBarComponent(
            navItemList = NavItemList.navItemList,
            currentRoute = currentNavItemRoute,
            modifier = modifier,
            onItemSelected = { route ->
                navController.navigate(route) {
                    popUpTo(navController.graph.startDestinationId) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        )
    }
}
