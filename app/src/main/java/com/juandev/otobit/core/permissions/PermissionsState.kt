package com.juandev.otobit.core.permissions

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
        if (get(permission) == PermissionStatus.PERMANENTLY_DENIED) openSettings() else requestPermission(permission)
    }
}

@Composable
fun rememberPermissionsState(): PermissionsState {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    // Which permissions were already requested (survives rotation); with a refusal it marks "don't ask again".
    var asked by rememberSaveable { mutableStateOf("") }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val music = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { asked += "MUSIC,"; tick++ }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { asked += "NOTIFICATIONS,"; tick++ }
    val statuses = remember(tick, asked) {
        AppPermission.entries.associateWith { permission ->
            val manifest = permission.manifestPermission()
            if (manifest == null) PermissionStatus.GRANTED else permissionStatus(
                granted = ContextCompat.checkSelfPermission(context, manifest) == PackageManager.PERMISSION_GRANTED,
                askedBefore = asked.contains("${permission.name},"),
                shouldShowRationale = context.findActivity()?.let { ActivityCompat.shouldShowRequestPermissionRationale(it, manifest) } ?: false,
            )
        }
    }
    return PermissionsState(
        statuses = statuses,
        requestPermission = { permission ->
            permission.manifestPermission()?.let { (if (permission == AppPermission.MUSIC) music else notifications).launch(it) }
        },
        openSettings = {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        },
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
