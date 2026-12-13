package com.jarvis.assistant.router

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskRoutingRegressionTest {
    @Test
    fun ordinaryQuestionsAndSmallTalkUseConversationRoute() {
        assertTrue(TaskRouting.isConversation("How are you today?"))
        assertTrue(TaskRouting.isConversation("What is the capital of India?"))
        assertTrue(TaskRouting.isConversation("Hello Jarvis"))
        assertTrue(TaskRouting.isConversation("Mujhe iska matlab batao"))
    }

    @Test
    fun phoneAndAppRequestsNeverUseConversationRoute() {
        assertFalse(TaskRouting.isConversation("Open WhatsApp"))
        assertFalse(TaskRouting.isConversation("Send a message to Rahul"))
        assertFalse(TaskRouting.isConversation("What are my notifications?"))
        assertFalse(TaskRouting.isConversation("Instagram chats check karo"))
    }

    @Test
    fun emptyOrPhoneSpecificInputDoesNotBecomeChat() {
        assertFalse(TaskRouting.isConversation(""))
        assertFalse(TaskRouting.isConversation("show my screen"))
        assertFalse(TaskRouting.isConversation("play music"))
    }
}
