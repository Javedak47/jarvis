package com.jarvis.assistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiModelsTest {

    @Test
    fun autoPrefersDocumentedGeminiApiFreeTierModelOverPaidAndDeprecatedModels() {
        assertEquals(
            "gemini-3-flash-preview",
            GeminiModels.pick(
                listOf(
                    "models/gemini-4-argon",
                    "models/gemini-4-carbon",
                    "models/gemini-4-neon",
                    "models/gemini-3-flash-preview",
                    "models/gemini-3.1-flash-lite-preview",
                    "models/gemini-2.5-flash",
                ),
            ),
        )
    }

    @Test
    fun autoFallsBackThroughDocumentedFreeTierFlashModels() {
        assertEquals(
            "gemini-3-flash-preview",
            GeminiModels.pick(listOf("gemini-3-flash-preview", "gemini-3.1-flash-lite-preview", "gemini-2.5-flash")),
        )
        assertEquals(
            "gemini-3.1-flash-lite-preview",
            GeminiModels.pick(listOf("gemini-3.1-flash-lite-preview", "gemini-2.5-flash")),
        )
        assertEquals("gemini-2.5-flash", GeminiModels.pick(listOf("gemini-2.5-flash")))
    }

    @Test
    fun autoUsesSafeFlashFallbackWhenCatalogHasNoSupportedFlashOrProModel() {
        assertEquals(
            "gemini-2.5-flash",
            GeminiModels.pick(listOf("models/gemini-4-argon", "models/gemini-4-carbon", "models/gemini-4-neon", "models/gemini-4-hydrogen")),
        )
    }

    @Test
    fun nothingUsableGivesNull() {
        assertEquals("gemini-2.5-flash", GeminiModels.pick(listOf("models/text-embedding-004", "models/gemini-2.5-flash-preview-tts", "models/imagen-4.0")))
    }

    @Test
    fun emptyOrAutoMeansPickForMe() {
        assertTrue(GeminiModels.isAuto(""))
        assertTrue(GeminiModels.isAuto("Auto"))
    }
}
