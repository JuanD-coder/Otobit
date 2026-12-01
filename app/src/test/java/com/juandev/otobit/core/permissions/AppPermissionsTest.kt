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
        assertEquals(PermissionStatus.GRANTED, permissionStatus(granted = true, blocked = true))
        assertEquals(PermissionStatus.REQUESTABLE, permissionStatus(granted = false, blocked = false))
        assertEquals(PermissionStatus.PERMANENTLY_DENIED, permissionStatus(granted = false, blocked = true))
    }

    @Test fun a_refusal_is_permanent_only_when_the_system_answered_without_showing_the_dialog() {
        // Refused instantly with no rationale: the system did not ask (don't ask again).
        assertTrue(systemRefusedWithoutAsking(granted = false, shouldShowRationale = false, elapsedMs = 80))
        // Dialog shown and dismissed with back / outside tap (or a first denial): still requestable.
        assertFalse(systemRefusedWithoutAsking(granted = false, shouldShowRationale = false, elapsedMs = 1_500))
        assertFalse(systemRefusedWithoutAsking(granted = false, shouldShowRationale = true, elapsedMs = 80))
        assertFalse(systemRefusedWithoutAsking(granted = true, shouldShowRationale = false, elapsedMs = 80))
    }

    @Test fun can_continue_only_with_music_granted() {
        assertTrue(canContinue(PermissionStatus.GRANTED))
        assertFalse(canContinue(PermissionStatus.REQUESTABLE))
        assertFalse(canContinue(PermissionStatus.PERMANENTLY_DENIED))
    }
}
