package com.jarvis.assistant.accessibility

import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ApplicationProvider
import com.jarvis.assistant.accessibility.JarvisAccessibilityService
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ScreenReaderTest {
    @Test
    fun windowChangeClearsThePreviousServiceSnapshot() {
        val service = Robolectric.setupService(JarvisAccessibilityService::class.java)
        try {
            val oldNode = AccessibilityNodeInfo.obtain()
            val oldSnapshot = ScreenSnapshot("old screen", mapOf(1 to oldNode), "com.example.old")
            val snapshotField = JarvisAccessibilityService::class.java.getDeclaredField("snapshot").apply {
                isAccessible = true
            }
            snapshotField.set(service, oldSnapshot)
            assertNotNull(snapshotField.get(service))

            service.onAccessibilityEvent(AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOWS_CHANGED))

            assertNull("window changes must invalidate the old node snapshot", snapshotField.get(service))
        } finally {
            service.onDestroy()
        }
    }

    @Test
    fun repeatedCapturesAndTemporaryNodeInspectionRemainSafe() {
        val service = Robolectric.setupService(JarvisAccessibilityService::class.java)
        try {
            repeat(25) {
                val snapshot = ScreenReader.capture(service)
                assertNotNull(snapshot.text)
                snapshot.release()
                snapshot.release()
            }

            val root = AccessibilityNodeInfo.obtain()
            val child = AccessibilityNodeInfo.obtain()
            try {
                child.text = "temporary child"
                root.addChild(child)
                repeat(25) {
                    org.junit.Assert.assertFalse(ScreenReader.containsSensitiveContent(root))
                }
            } finally {
                runCatching { child.recycle() }
                runCatching { root.recycle() }
            }
        } finally {
            service.onDestroy()
        }
    }

    @Test
    fun releaseIsSafeToCallMoreThanOnce() {
        val node = AccessibilityNodeInfo.obtain()
        val snapshot = ScreenSnapshot("screen", mapOf(1 to node), "com.example")
        snapshot.release()
        snapshot.release()
    }
}
