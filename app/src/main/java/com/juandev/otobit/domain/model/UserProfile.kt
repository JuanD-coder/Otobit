package com.juandev.otobit.domain.model

/** Who the home banner welcomes: an optional display name and an optional avatar file path. */
data class UserProfile(val name: String = "", val avatarPath: String? = null) {
    val welcomeTitle: String get() = if (name.isBlank()) "Welcome back" else "Welcome back, ${name.trim()}"

    /** Avatar fallback: the name's first letter, else the app's "O". */
    val initial: String get() = name.trim().firstOrNull()?.uppercase() ?: "O"
}
