package com.juandev.otobit.core.permissions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FileEditAccessTest {
    @Test fun from_31_the_status_follows_the_media_management_switch() {
        assertEquals(PermissionStatus.GRANTED, fileEditStatus(sdk = 31, canManageMedia = true))
        assertEquals(PermissionStatus.REQUESTABLE, fileEditStatus(sdk = 31, canManageMedia = false))
        assertEquals(PermissionStatus.GRANTED, fileEditStatus(sdk = 37, canManageMedia = true))
    }

    @Test fun on_30_android_asks_once_when_saving() {
        assertEquals(PermissionStatus.ON_DEMAND, fileEditStatus(sdk = 30, canManageMedia = false))
        assertEquals("Android will ask once when you save.", AppPermission.FILES.description(30).takeLast(36))
    }

    @Test fun is_optional_and_has_no_runtime_permission() {
        assertFalse(AppPermission.FILES.required)
        assertNull(AppPermission.FILES.manifestPermission(34))
        assertEquals("Edit song files", AppPermission.FILES.title)
        assertEquals("Save edited info and covers into the music files", AppPermission.FILES.description(34))
    }

    @Test fun continue_rule_is_unchanged() {
        assertTrue(canContinue(PermissionStatus.GRANTED))
        assertFalse(canContinue(PermissionStatus.ON_DEMAND))
    }
}
