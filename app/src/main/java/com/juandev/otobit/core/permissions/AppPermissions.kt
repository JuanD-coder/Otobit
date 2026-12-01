package com.juandev.otobit.core.permissions

import android.Manifest
import android.os.Build

/** The runtime permissions Otobit asks for. The OS is the only source of truth for their state. */
enum class AppPermission(val title: String, val description: String, val required: Boolean) {
    MUSIC("Music library", "Find and play the songs stored on your device.", required = true),
    NOTIFICATIONS("Notifications", "Playback controls in the notification shade and on the lock screen.", required = false),
    /** Special access, not a runtime permission: "Media management apps" (Android 12+) lets saves skip the per-file dialog. */
    FILES("Edit song files", "Save edited info and covers into the music files", required = false);

    /** [description], plus what to expect on Android 11, which has no such switch and asks once per save. */
    fun description(sdk: Int = Build.VERSION.SDK_INT): String =
        if (this == FILES && sdk < Build.VERSION_CODES.S) "$description. Android will ask once when you save." else description

    /** The manifest permission to request on [sdk], or null when the system grants it implicitly. */
    fun manifestPermission(sdk: Int = Build.VERSION.SDK_INT): String? = when (this) {
        MUSIC -> if (sdk >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
        NOTIFICATIONS -> if (sdk >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.POST_NOTIFICATIONS else null
        FILES -> null
    }
}

/** [ON_DEMAND]: nothing to grant up front; Android asks when the feature is used (file edits on Android 11). */
enum class PermissionStatus { GRANTED, REQUESTABLE, PERMANENTLY_DENIED, ON_DEMAND }

/** Android 12+: follows the "Media management apps" switch ([canManageMedia]); Android 11 has none. */
fun fileEditStatus(sdk: Int, canManageMedia: Boolean): PermissionStatus = when {
    sdk < Build.VERSION_CODES.S -> PermissionStatus.ON_DEMAND
    canManageMedia -> PermissionStatus.GRANTED
    else -> PermissionStatus.REQUESTABLE
}

/** [blocked] means the system refused a request without showing its dialog (the user chose "don't ask again"). */
fun permissionStatus(granted: Boolean, blocked: Boolean): PermissionStatus = when {
    granted -> PermissionStatus.GRANTED
    blocked -> PermissionStatus.PERMANENTLY_DENIED
    else -> PermissionStatus.REQUESTABLE
}

/** Below this, a refusal came back without the dialog being shown: nobody can read and answer it that fast. */
const val INSTANT_REFUSAL_MS = 400L

/**
 * Whether a request was refused by the system itself rather than by the user in the dialog. A dialog dismissed
 * with back or an outside tap also returns "denied" without a rationale, but only after it was on screen.
 */
fun systemRefusedWithoutAsking(granted: Boolean, shouldShowRationale: Boolean, elapsedMs: Long): Boolean =
    !granted && !shouldShowRationale && elapsedMs < INSTANT_REFUSAL_MS

/** The app is usable once the music library is readable; everything else is optional. */
fun canContinue(music: PermissionStatus): Boolean = music == PermissionStatus.GRANTED
