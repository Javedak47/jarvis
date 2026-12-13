package com.jarvis.assistant.voice

import com.jarvis.assistant.ai.AiMode
import org.junit.Assert.assertEquals
import org.junit.Test

class SpeechRecognitionPolicyTest {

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
    fun lockedOnlineRecognitionIsUnavailable() {
        assertEquals(
            SpeechRecognitionRoute.UNAVAILABLE,
            SpeechRecognitionPolicy.select(AiMode.ONLINE, "hi", locked = true, bundledOfflineEnglishReady = false),
        )
    }
}
