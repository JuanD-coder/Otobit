package com.juandev.otobit.core.permissions

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

/** Live permission state read from the OS: checked synchronously on composition and again on every resume. */
class PermissionsState internal constructor(
    private val statuses: Map<AppPermission, PermissionStatus>,
    private val requestPermission: (AppPermission) -> Unit,
    private val openSettings: () -> Unit,
) {
    operator fun get(permission: AppPermission): PermissionStatus = statuses.getValue(permission)

    /** Shows the system dialog, or opens the app settings when the system will not ask again. */
    fun act(permission: AppPermission) {
        if (get(permission) == PermissionStatus.ON_DEMAND) return
        if (get(permission) == PermissionStatus.PERMANENTLY_DENIED) openSettings() else requestPermission(permission)
    }
}

@Composable
fun rememberPermissionsState(): PermissionsState {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    // Permissions the system refused without asking in this session; found out by trying, never guessed up front.
    var blocked by remember { mutableStateOf(emptySet<AppPermission>()) }
    var requestedAt by remember { mutableLongStateOf(0L) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    fun rationale(manifest: String) = context.findActivity()?.let { ActivityCompat.shouldShowRequestPermissionRationale(it, manifest) } ?: false
    val openSettings = {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
    fun onResult(permission: AppPermission, granted: Boolean) {
        val manifest = permission.manifestPermission() ?: return
        if (systemRefusedWithoutAsking(granted, rationale(manifest), SystemClock.elapsedRealtime() - requestedAt)) {
            blocked = blocked + permission
            openSettings()
        }
        tick++
    }
    val music = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onResult(AppPermission.MUSIC, it) }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onResult(AppPermission.NOTIFICATIONS, it) }
    val statuses = remember(tick, blocked) {
        AppPermission.entries.associateWith { permission ->
            val manifest = permission.manifestPermission()
            if (permission == AppPermission.FILES) fileEditStatus(
                Build.VERSION.SDK_INT,
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && MediaStore.canManageMedia(context),
            ) else if (manifest == null) PermissionStatus.GRANTED else permissionStatus(
                granted = ContextCompat.checkSelfPermission(context, manifest) == PackageManager.PERMISSION_GRANTED,
                blocked = permission in blocked,
            )
        }
    }
    return PermissionsState(
        statuses = statuses,
        requestPermission = { permission ->
            if (permission == AppPermission.FILES) {
                // The system page for "Media management apps"; the status is re-read on resume.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) context.startActivity(
                    Intent(Settings.ACTION_REQUEST_MANAGE_MEDIA, Uri.fromParts("package", context.packageName, null))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } else permission.manifestPermission()?.let {
                requestedAt = SystemClock.elapsedRealtime()
                (if (permission == AppPermission.MUSIC) music else notifications).launch(it)
            }
        },
        openSettings = openSettings,
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
