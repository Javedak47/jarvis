package com.jarvis.assistant.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveListeningPolicyTest {
    @Test
    fun manualSensitivityIsBoundedAndHigherSensitivityLowersThreshold() {
        val quiet = SpeechRecognitionPolicy.speechThreshold(0.01f, 1f, 0.5f, true)
        val sensitive = SpeechRecognitionPolicy.speechThreshold(0.01f, 1f, 2f, true)
        assertTrue(quiet > sensitive)
        assertTrue(quiet <= 0.12f)
        assertTrue(sensitive >= 0.008f)
    }

    @Test
    fun adaptiveModeUsesLearnedNoiseButManualModeDoesNot() {
        val adaptive = SpeechRecognitionPolicy.speechThreshold(0.04f, 1f, 1f, true)
        val manual = SpeechRecognitionPolicy.speechThreshold(0.04f, 1f, 1f, false)
        assertTrue(adaptive > manual)
        assertEquals(0.02f, manual, 0.0001f)
    }

    @Test
    fun invalidSensitivityFallsBackToNeutralAndWindowIsExactlySixSeconds() {
        val neutral = SpeechRecognitionPolicy.speechThreshold(0f, 1f, 1f, false)
        val invalid = SpeechRecognitionPolicy.speechThreshold(0f, 1f, Float.NaN, false)
        assertEquals(neutral, invalid, 0.0001f)
        assertEquals(6_000L, SpeechRecognitionPolicy.followUpWindowMs(true))
        assertEquals(0L, SpeechRecognitionPolicy.followUpWindowMs(false))
    }
}
