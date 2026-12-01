package com.juandev.otobit.domain.model

import androidx.annotation.DrawableRes
import com.juandev.otobit.core.navigation.RouteDestination

data class NavItem(
    val label: String,
    @DrawableRes val icon: Int,
    @DrawableRes val iconSelected: Int,
    val route: RouteDestination
)
