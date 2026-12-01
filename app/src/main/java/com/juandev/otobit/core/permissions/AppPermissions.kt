package com.juandev.otobit.core.permissions

import android.Manifest
import android.os.Build

/** The runtime permissions Otobit asks for. The OS is the only source of truth for their state. */
enum class AppPermission(val title: String, val description: String, val required: Boolean) {
    MUSIC("Music library", "Find and play the songs stored on your device.", required = true),
    NOTIFICATIONS("Notifications", "Playback controls in the notification shade and on the lock screen.", required = false);

    /** The manifest permission to request on [sdk], or null when the system grants it implicitly. */
    fun manifestPermission(sdk: Int = Build.VERSION.SDK_INT): String? = when (this) {
        MUSIC -> if (sdk >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
        NOTIFICATIONS -> if (sdk >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.POST_NOTIFICATIONS else null
    }
}

enum class PermissionStatus { GRANTED, REQUESTABLE, PERMANENTLY_DENIED }

/** [PERMANENTLY_DENIED] once the user was asked, refused, and the system will not show the dialog again. */
fun permissionStatus(granted: Boolean, askedBefore: Boolean, shouldShowRationale: Boolean): PermissionStatus = when {
    granted -> PermissionStatus.GRANTED
    askedBefore && !shouldShowRationale -> PermissionStatus.PERMANENTLY_DENIED
    else -> PermissionStatus.REQUESTABLE
}

/** The app is usable once the music library is readable; everything else is optional. */
fun canContinue(music: PermissionStatus): Boolean = music == PermissionStatus.GRANTED
