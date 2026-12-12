package com.jarvis.assistant.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceResourceCleanupTest {
    @Test
    fun everyResourceIsReleasedEvenWhenEarlierCleanupFails() {
        val released = mutableListOf<String>()
        val failures = mutableListOf<String>()

        releaseServiceResources(
            releaseVoice = {
                released += "voice"
                error("native voice release failed")
            },
            cancelSpeech = { released += "speech" },
            shutdownSpeaker = { released += "speaker" },
            onFailure = { resource, _ -> failures += resource }
        )

        assertEquals(listOf("voice", "speech", "speaker"), released)
        assertEquals(listOf("voice input"), failures)
    }

    @Test
    fun failureReporterCannotPreventRemainingCleanup() {
        val released = mutableListOf<String>()

        releaseServiceResources(
            releaseVoice = { released += "voice"; error("cleanup failed") },
            cancelSpeech = { released += "speech" },
            shutdownSpeaker = { released += "speaker" },
            onFailure = { _, _ -> error("logger failed") }
        )

        assertEquals(listOf("voice", "speech", "speaker"), released)
        assertTrue(released.contains("speaker"))
    }
}
