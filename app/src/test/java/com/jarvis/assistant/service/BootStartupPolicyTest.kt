package com.jarvis.assistant.service

import android.content.Intent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BootStartupPolicyTest {
    private val receiver = BootReceiver()

    @Test fun promptsOnlyWhenBothBootAndJarvisWereEnabled() {
        assertTrue(receiver.shouldPrompt(Intent.ACTION_BOOT_COMPLETED, true, true))
        assertFalse(receiver.shouldPrompt(Intent.ACTION_BOOT_COMPLETED, false, true))
        assertFalse(receiver.shouldPrompt(Intent.ACTION_BOOT_COMPLETED, true, false))
        assertFalse(receiver.shouldPrompt(Intent.ACTION_BOOT_COMPLETED, false, false))
    }

    @Test fun notificationPermissionIsRequiredOnlyOnAndroid13AndNewerWhenNotGranted() {
        assertFalse(receiver.needsNotificationPermission(32, false))
        assertFalse(receiver.needsNotificationPermission(33, true))
        assertTrue(receiver.needsNotificationPermission(33, false))
        assertTrue(receiver.needsNotificationPermission(34, false))
    }

    @Test fun ignoresOtherBroadcasts() {
        assertFalse(receiver.shouldPrompt(Intent.ACTION_SCREEN_OFF, true, true))
        assertFalse(receiver.shouldPrompt(null, true, true))
    }
}
