package com.juandev.otobit.core.components

import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import com.juandev.otobit.core.navigation.NavItemList
import com.juandev.otobit.core.navigation.RouteDestination
import com.juandev.otobit.domain.model.NavItem
import com.juandev.otobit.presentation.ui.components.ToggleGlyph

@Composable
fun NavigationBarComponent(
    navItemList: List<NavItem>,
    currentRoute: RouteDestination?,
    onItemSelected: (RouteDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    NavigationBar(modifier = modifier) {
        navItemList.forEach { item ->
            val selected = item.route == currentRoute
            NavigationBarItem(
                selected = selected,
                onClick = { onItemSelected(item.route) },
                icon = {
                    // Selected tab swaps to the filled glyph and pops.
                    ToggleGlyph(
                        icon = if (selected) item.iconSelected else item.icon,
                        active = selected,
                        contentDescription = item.label,
                    )
                },
                label = { Text(text = item.label) }
            )
        }
    }
}

@Composable
fun NavigationBar(navController: NavHostController, currentNavItemRoute: RouteDestination?) {
    if (NavItemList.navItemList.isNotEmpty()) {
        NavigationBarComponent(
            navItemList = NavItemList.navItemList,
            currentRoute = currentNavItemRoute,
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