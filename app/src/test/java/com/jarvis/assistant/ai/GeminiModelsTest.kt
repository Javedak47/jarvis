package com.jarvis.assistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiModelsTest {

    @Test
    fun autoPrefersCurrentFlashCandidatesAndExcludesPaidProModels() {
        assertEquals(
            "gemini-3.8-flash",
            GeminiModels.pick(
                listOf(
                    "models/gemini-4-carbon-pro",
                    "models/gemini-3.9-pro",
                    "models/gemini-3.8-flash",
                    "models/gemini-3.5-flash",
                    "models/gemini-3.1-flash-lite",
                    "models/gemini-3-flash-preview",
                ),
            ),
        )
        assertEquals(
            "gemini-3.5-flash",
            GeminiModels.pick(listOf("gemini-3.9-pro", "gemini-3.5-flash")),
        )
        assertEquals(
            "gemini-3.1-flash-lite",
            GeminiModels.pick(listOf("gemini-3.9-pro", "gemini-3.1-flash-lite")),
        )
    }

    @Test
    fun autoDynamicallySelectsNewFlashVersionsWithoutHardcodedIds() {
        assertEquals("gemini-9.2-flash", GeminiModels.pick(listOf("models/gemini-9.2-flash", "models/gemini-8.1-flash-lite", "models/gemini-9.1-pro")))
    }

    @Test
    fun autoSortsSemanticNumericVersionsCorrectly() {
        assertEquals(
            "gemini-4.0-flash",
            GeminiModels.pick(listOf("gemini-3.9-flash", "gemini-3.10-flash", "gemini-4.0-flash")),
        )
        assertEquals(
            "gemini-3.10-flash",
            GeminiModels.pick(listOf("gemini-3.9-flash", "gemini-3.10-flash")),
        )
    }

    @Test
    fun autoReturnsNoModelWhenOnlyPaidProModelsAreListed() {
        assertNull(
            GeminiModels.pick(listOf("models/gemini-4-carbon-pro", "models/gemini-3.9-pro")),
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
