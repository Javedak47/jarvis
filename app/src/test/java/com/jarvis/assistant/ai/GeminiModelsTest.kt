package com.jarvis.assistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiModelsTest {

    @Test
    fun autoPrefersDocumentedGeminiApiFreeTierModelOverPaidAndDeprecatedModels() {
        assertEquals(
            "gemini-3.8-flash",
            GeminiModels.pick(
                listOf(
                    "models/gemini-4-argon",
                    "models/gemini-4-carbon",
                    "models/gemini-4-neon",
                    "models/gemini-3.8-flash",
                    "models/gemini-3.6-flash",
                ),
            ),
        )
    }

    @Test
    fun autoFallsBackThroughDocumentedFreeTierFlashModels() {
        assertEquals(
            "gemini-3.8-flash",
            GeminiModels.pick(listOf("gemini-3.8-flash", "gemini-3.6-flash", "gemini-3.5-flash-lite")),
        )
        assertEquals(
            "gemini-3.6-flash",
            GeminiModels.pick(listOf("gemini-3.6-flash", "gemini-3.5-flash-lite")),
        )
        assertEquals("gemini-3.5-flash-lite", GeminiModels.pick(listOf("gemini-3.5-flash-lite")))
    }

    @Test
    fun autoDoesNotSelectPremiumOrUnsupportedModelsWhenNoFreeModelIsListed() {
        assertNull(
            GeminiModels.pick(listOf("models/gemini-4-argon", "models/gemini-4-carbon", "models/gemini-4-neon", "models/gemini-4-hydrogen")),
        )
    }

    @Test
    fun nothingUsableGivesNull() {
        assertNull(GeminiModels.pick(listOf("models/text-embedding-004", "models/gemini-2.5-flash-preview-tts", "models/imagen-4.0")))
    }

    @Test
    fun emptyOrAutoMeansPickForMe() {
        assertTrue(GeminiModels.isAuto(""))
        assertTrue(GeminiModels.isAuto("Auto"))
    }
}
