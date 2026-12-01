package com.juandev.otobit.core.navigation

import kotlinx.serialization.Serializable

@Serializable
sealed interface RouteDestination

@Serializable
data object Home: RouteDestination

@Serializable
data object Artists: RouteDestination

@Serializable
data object AllSongs: RouteDestination

@Serializable
data object PlayList: RouteDestination

@Serializable
data object Splash: RouteDestination

@Serializable
data object PlayerNow: RouteDestination

@Serializable
data object Settings: RouteDestination
