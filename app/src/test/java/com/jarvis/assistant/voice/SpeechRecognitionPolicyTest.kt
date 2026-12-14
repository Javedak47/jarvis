package com.jarvis.assistant.voice

import com.jarvis.assistant.ai.AiMode
import org.junit.Assert.assertEquals
import org.junit.Test

class SpeechRecognitionPolicyTest {

    @Test
    fun rejectsLowConfidenceTranscript() {
        assertEquals(false, SpeechRecognitionPolicy.acceptsTranscript("open YouTube", 0.54f))
        assertEquals(true, SpeechRecognitionPolicy.acceptsTranscript("open YouTube", 0.56f))
        assertEquals(true, SpeechRecognitionPolicy.acceptsTranscript("open YouTube", -1f))
    }

    @Test
    fun rejectsEmptyAndNoiseLikeTranscript() {
        assertEquals(false, SpeechRecognitionPolicy.acceptsTranscript("..."))
        assertEquals(false, SpeechRecognitionPolicy.acceptsTranscript("ha ha ha ha ha ha"))
    }

    @Test
    fun allowsPlausibleTranscriptWhenProviderOmitsConfidence() {
        assertEquals(true, SpeechRecognitionPolicy.acceptsTranscript("WhatsApp kholo"))
        assertEquals(true, SpeechRecognitionPolicy.acceptsTranscript("वापस जाओ"))
    }

    @Test
    fun installedHindiOfflineModelUsesSherpa() {
        assertEquals(SpeechRecognitionRoute.BUNDLED_OFFLINE_HINDI, SpeechRecognitionPolicy.select(AiMode.OFFLINE, "hi", false, false, true))
    }

    @Test
    fun autoModePrefersInstalledHindiOfflineModel() {
        assertEquals(SpeechRecognitionRoute.BUNDLED_OFFLINE_HINDI, SpeechRecognitionPolicy.select(AiMode.AUTO, "hi", false, false, true))
    }

    @Test
    fun hindiOfflineUsesOnlyAndroidOnDeviceRecognizer() {
        assertEquals(
            SpeechRecognitionRoute.ANDROID_ON_DEVICE,
            SpeechRecognitionPolicy.select(AiMode.OFFLINE, "hi", locked = false, bundledOfflineEnglishReady = false),
        )
    }

    @Test
    fun hindiOfflineNeverFallsBackToGeneralRecognizerWhenLocked() {
        assertEquals(
            SpeechRecognitionRoute.UNAVAILABLE,
            SpeechRecognitionPolicy.select(AiMode.OFFLINE, "hi", locked = true, bundledOfflineEnglishReady = false),
        )
    }

    @Test
    fun hindiOnlineUsesGeneralAndroidRecognizer() {
        assertEquals(
            SpeechRecognitionRoute.GENERAL_ANDROID,
            SpeechRecognitionPolicy.select(AiMode.ONLINE, "hi", locked = false, bundledOfflineEnglishReady = false),
        )
    }

    @Test
    fun hindiAutoUsesGeneralAndroidRecognizer() {
        assertEquals(
            SpeechRecognitionRoute.GENERAL_ANDROID,
            SpeechRecognitionPolicy.select(AiMode.AUTO, "hi", locked = false, bundledOfflineEnglishReady = false),
        )
    }

    @Test
    fun englishOfflineUsesBundledModelWhenReady() {
        assertEquals(
            SpeechRecognitionRoute.BUNDLED_OFFLINE,
            SpeechRecognitionPolicy.select(AiMode.OFFLINE, "en", locked = false, bundledOfflineEnglishReady = true),
        )
    }

    @Test
    fun englishOfflineDoesNotFallBackToNetworkWhenModelMissing() {
        assertEquals(
            SpeechRecognitionRoute.UNAVAILABLE,
            SpeechRecognitionPolicy.select(AiMode.OFFLINE, "en", locked = false, bundledOfflineEnglishReady = false),
        )
    }

    @Test
    fun missingHindiModelKeepsExistingAutoFallback() {
        assertEquals(SpeechRecognitionRoute.GENERAL_ANDROID, SpeechRecognitionPolicy.select(AiMode.AUTO, "hi", false, false, false))
    }

    @Test
    fun explicitOnlineModeDoesNotSwitchToLocalHindiModel() {
        assertEquals(SpeechRecognitionRoute.GENERAL_ANDROID, SpeechRecognitionPolicy.select(AiMode.ONLINE, "hi", false, false, true))
    }

    @Test
    fun lockedOnlineRecognitionIsUnavailable() {
        assertEquals(
            SpeechRecognitionRoute.UNAVAILABLE,
            SpeechRecognitionPolicy.select(AiMode.ONLINE, "hi", locked = true, bundledOfflineEnglishReady = false),
        )
    }
}
