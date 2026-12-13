package com.jarvis.assistant.service

import com.jarvis.assistant.tasks.TaskType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelTaskDispatchTest {
    @Test
    fun chatTaskInvokesOnlyChatRunner() {
        var phoneCalled = false
        var chatCalled = false

        val result = ModelTaskDispatch.run(
            TaskType.CHAT,
            phone = { phoneCalled = true; "phone" },
            chat = { chatCalled = true; "chat" },
        )

        assertEquals("chat", result)
        assertFalse(phoneCalled)
        assertTrue(chatCalled)
    }

    @Test
    fun phoneTaskInvokesOnlyPhoneRunner() {
        var phoneCalled = false
        var chatCalled = false

        val result = ModelTaskDispatch.run(
            TaskType.PHONE,
            phone = { phoneCalled = true; "phone" },
            chat = { chatCalled = true; "chat" },
        )

        assertEquals("phone", result)
        assertTrue(phoneCalled)
        assertFalse(chatCalled)
    }
}
