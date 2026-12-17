package com.jarvis.assistant.router

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskRoutingTest {

    @Test
    fun plainQuestionsAndSmallTalkGoToChat() {
        for (t in listOf("What is the capital of France?", "Who wrote Hamlet", "Explain how a VPN works", "Tell me a joke",
            "How are you", "Thank you", "Kya haal hai")) assertTrue(t, TaskRouting.isConversation(t))
    }

    @Test
    fun HindiAndHinglishConversationAndPhoneRequestsRouteSeparately() {
        for (text in listOf("मुझे मौसम समझाओ", "मुझे एक कहानी सुनाओ", "Mujhe ek kahani sunao")) {
            assertTrue(text, TaskRouting.isConversation(text))
        }
        for (text in listOf("यूट्यूब पर CCNA कोर्स खोजो", "WhatsApp पर Rahul को message भेजो")) {
            assertFalse(text, TaskRouting.isConversation(text))
        }
    }

    @Test
    fun HindiConversationAndAmbiguousCommandsDoNotFallIntoPhoneControl() {
        for (text in listOf("बात करो", "मैं क्या बताऊँ आपको", "ऑनलाइन कनेक्ट करो", "बंद करो")) {
            assertTrue(text, TaskRouting.isConversation(text))
        }
        for (text in listOf("अभी मेरा स्क्रीन पर क्या दिख रहा है", "ऑनलाइन फोन को कंट्रोल करो")) {
            assertFalse(text, TaskRouting.isConversation(text))
        }
    }

    @Test
    fun anythingToDoOnThePhoneGoesToPhoneControl() {
        // These went to a chat model that cannot touch the phone, because they don't start with a listed verb.
        for (t in listOf("Find a CCNA course on YouTube", "Message mum that I'm late", "Check my notifications",
            "Search for a CCNA 1 course and open the first video", "Subscribe to this channel", "Watch the latest MKBHD video",
            "What's on my screen", "Who messaged me", "Can you open WhatsApp", "What's the weather today",
            "Reply to the last email", "Like this video")) assertFalse(t, TaskRouting.isConversation(t))
    }
}
