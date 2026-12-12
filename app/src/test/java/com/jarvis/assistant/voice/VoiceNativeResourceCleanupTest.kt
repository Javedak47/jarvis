package com.jarvis.assistant.voice

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceNativeResourceCleanupTest {
    @Test
    fun everyNativeResourceIsReleasedWhenEarlierCleanupFails() {
        val released = mutableListOf<String>()

        releaseVoiceNativeResources(
            cancelCommand = { released += "command"; error("stream release failed") },
            releaseSpotter = { released += "spotter"; error("spotter release failed") },
            releaseRecognizer = { released += "recognizer" },
        )

        assertEquals(listOf("command", "spotter", "recognizer"), released)
    }

    @Test
    fun failureReporterCannotPreventRemainingNativeCleanup() {
        val released = mutableListOf<String>()

        releaseVoiceNativeResources(
            cancelCommand = { released += "command"; error("stream release failed") },
            releaseSpotter = { released += "spotter" },
            releaseRecognizer = { released += "recognizer" },
            onFailure = { _, _ -> error("diagnostics failed") },
        )

        assertEquals(listOf("command", "spotter", "recognizer"), released)
    }
}
