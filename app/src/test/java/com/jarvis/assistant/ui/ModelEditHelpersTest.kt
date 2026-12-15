package com.jarvis.assistant.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelEditHelpersTest {
    @Test fun freeKeyLinksAreProviderSpecific() {
        assertEquals("https://aistudio.google.com/apikey", freeKeyUrlForProvider("gemini"))
        assertEquals("https://console.groq.com/keys", freeKeyUrlForProvider("groq"))
        assertEquals(null, freeKeyUrlForProvider("anthropic"))
    }

    @Test fun geminiKeyPatternIsRecognizedWithoutAcceptingOtherProviders() {
        val key = "AIza" + "A".repeat(32)
        assertTrue(isRecognizedFreeKey("gemini", key))
        assertTrue(isRecognizedFreeKey("gemini", "  \"$key\"\n"))
        assertTrue(isRecognizedFreeKey("gemini", "AQ." + "A".repeat(40)))
        assertEquals(key, sanitizeApiKey("  \"$key\"\r\n"))
        assertFalse(isRecognizedFreeKey("groq", key))
        assertFalse(isRecognizedFreeKey("gemini", "not-a-key"))
    }

    @Test fun groqKeyPatternIsRecognizedWithoutAcceptingOtherProviders() {
        val key = "gsk_" + "a".repeat(32)
        assertTrue(isRecognizedFreeKey("groq", key))
        assertFalse(isRecognizedFreeKey("gemini", key))
        assertFalse(isRecognizedFreeKey("groq", "gsk_short"))
    }
}
