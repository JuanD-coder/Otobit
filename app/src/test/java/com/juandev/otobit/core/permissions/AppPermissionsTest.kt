package com.juandev.otobit.core.permissions

import android.Manifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppPermissionsTest {
    @Test fun music_uses_the_audio_permission_on_33_and_storage_below() {
        assertEquals(Manifest.permission.READ_MEDIA_AUDIO, AppPermission.MUSIC.manifestPermission(33))
        assertEquals(Manifest.permission.READ_MEDIA_AUDIO, AppPermission.MUSIC.manifestPermission(37))
        assertEquals(Manifest.permission.READ_EXTERNAL_STORAGE, AppPermission.MUSIC.manifestPermission(30))
        assertEquals(Manifest.permission.READ_EXTERNAL_STORAGE, AppPermission.MUSIC.manifestPermission(32))
    }

    @Test fun notifications_need_a_runtime_permission_only_from_33() {
        assertEquals(Manifest.permission.POST_NOTIFICATIONS, AppPermission.NOTIFICATIONS.manifestPermission(33))
        assertNull(AppPermission.NOTIFICATIONS.manifestPermission(32))
        assertNull(AppPermission.NOTIFICATIONS.manifestPermission(30))
    }

    @Test fun only_music_is_required() {
        assertTrue(AppPermission.MUSIC.required)
        assertFalse(AppPermission.NOTIFICATIONS.required)
    }

    @Test fun status_reducer() {
        assertEquals(PermissionStatus.GRANTED, permissionStatus(granted = true, askedBefore = true, shouldShowRationale = false))
        assertEquals(PermissionStatus.REQUESTABLE, permissionStatus(granted = false, askedBefore = false, shouldShowRationale = false))
        assertEquals(PermissionStatus.REQUESTABLE, permissionStatus(granted = false, askedBefore = true, shouldShowRationale = true))
        assertEquals(PermissionStatus.PERMANENTLY_DENIED, permissionStatus(granted = false, askedBefore = true, shouldShowRationale = false))
    }

    @Test fun can_continue_only_with_music_granted() {
        assertTrue(canContinue(PermissionStatus.GRANTED))
        assertFalse(canContinue(PermissionStatus.REQUESTABLE))
        assertFalse(canContinue(PermissionStatus.PERMANENTLY_DENIED))
    }
}
