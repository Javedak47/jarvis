package com.jarvis.assistant.service

import com.jarvis.assistant.tasks.TaskType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelTaskDispatchTest {
    @Test
    fun chatTaskNeverChecksAccessibilityAndInvokesOnlyChatRunner() {
        var accessibilityChecked = false
        var phoneCalled = false
        var chatCalled = false

        val result = ModelTaskDispatch.run(
            type = TaskType.CHAT,
            phoneAvailable = { accessibilityChecked = true; false },
            phoneUnavailable = { "unavailable" },
            phone = { phoneCalled = true; "phone" },
            chat = { chatCalled = true; "chat" },
        )

        assertEquals("chat", result)
        assertFalse(accessibilityChecked)
        assertFalse(phoneCalled)
        assertTrue(chatCalled)
    }

    @Test
    fun phoneTaskWithoutAccessibilityReturnsUnavailableWithoutRunningPhoneOrChat() {
        var phoneCalled = false
        var chatCalled = false
        var unavailableCalled = false

        val result = ModelTaskDispatch.run(
            type = TaskType.PHONE,
            phoneAvailable = { false },
            phoneUnavailable = { unavailableCalled = true; "phone control unavailable" },
            phone = { phoneCalled = true; "phone" },
            chat = { chatCalled = true; "chat" },
        )

        assertEquals("phone control unavailable", result)
        assertTrue(unavailableCalled)
        assertFalse(phoneCalled)
        assertFalse(chatCalled)
    }

    @Test
    fun phoneTaskWithAccessibilityRunsOnlyPhoneRunner() {
        var phoneCalled = false
        var chatCalled = false
        var unavailableCalled = false

        val result = ModelTaskDispatch.run(
            type = TaskType.PHONE,
            phoneAvailable = { true },
            phoneUnavailable = { unavailableCalled = true; "unavailable" },
            phone = { phoneCalled = true; "phone" },
            chat = { chatCalled = true; "chat" },
        )

        assertEquals("phone", result)
        assertTrue(phoneCalled)
        assertFalse(chatCalled)
        assertFalse(unavailableCalled)
    }

    @Test
    fun disconnectedOrReplacedAccessibilitySessionCannotReuseStaleService() {
        val originalSession = Any()
        var stalePhoneActionInvoked = false

        assertTrue(AccessibilitySessionGuard.isCurrent(originalSession, originalSession))
        if (AccessibilitySessionGuard.isCurrent(originalSession, null)) stalePhoneActionInvoked = true
        if (AccessibilitySessionGuard.isCurrent(originalSession, Any())) stalePhoneActionInvoked = true
        assertFalse(stalePhoneActionInvoked)
    }
}
