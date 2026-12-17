package com.jarvis.assistant.voice

import com.jarvis.assistant.ai.AiMode
import org.junit.Assert.assertEquals
import org.junit.Test

class SpeechRecognitionPolicyTest {

    @Test
    fun androidFallbackKeepsOrdinaryConversationForChatRouting() {
        assertEquals("How are you today?", SpeechRecognitionPolicy.selectTranscript(listOf("...", "How are you today?")))
        assertEquals("Mujhe ek kahani sunao", SpeechRecognitionPolicy.selectTranscript(listOf("Mujhe ek kahani sunao")))
        assertEquals("मुझे मौसम समझाओ", SpeechRecognitionPolicy.selectTranscript(listOf("मुझे मौसम समझाओ")))
    }

    @Test
    fun androidFallbackSkipsLowConfidenceAlternative() {
        assertEquals(
            "Open YouTube",
            SpeechRecognitionPolicy.selectTranscript(listOf("Open YouTube", "Open YouTube"), floatArrayOf(0.2f, 0.9f)),
        )
    }

    @Test
    fun rejectsLowConfidenceTranscript() {
        assertEquals(false, SpeechRecognitionPolicy.acceptsTranscript("open YouTube", 0.54f))
        assertEquals(true, SpeechRecognitionPolicy.acceptsTranscript("open YouTube", 0.56f))
        assertEquals(true, SpeechRecognitionPolicy.acceptsTranscript("open YouTube", -1f))
    }

    @Test
    fun rejectsShortUnknownSingleWordButKeepsKnownCommands() {
        assertEquals(false, SpeechRecognitionPolicy.acceptsTranscript("hmm"))
        assertEquals(false, SpeechRecognitionPolicy.acceptsTranscript("okay"))
        assertEquals(true, SpeechRecognitionPolicy.acceptsTranscript("stop"))
        assertEquals(true, SpeechRecognitionPolicy.acceptsTranscript("रुको"))
    }

    @Test
    fun rejectsTranscriptThatRepeatsRecentJarvisSpeech() {
        assertEquals(
            false,
            SpeechRecognitionPolicy.acceptsTranscript(
                "The weather today is sunny",
                recentlySpoken = "The weather today is sunny",
            ),
        )
        assertEquals(true, SpeechRecognitionPolicy.acceptsTranscript("कल मौसम कैसा रहेगा", recentlySpoken = "The weather today is sunny"))
    }

    @Test
    fun ttsGateAllowsOnlyLoudWakeWordAndUsesSevenHundredMillisecondCooldown() {
        assertEquals(false, SpeechRecognitionPolicy.isTtsWakeCandidate(0.079f))
        assertEquals(true, SpeechRecognitionPolicy.isTtsWakeCandidate(0.08f))
        assertEquals(700L, SpeechRecognitionPolicy.POST_TTS_ECHO_COOLDOWN_MS)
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
    fun semanticGateAllowsOnlyExplicitCompleteAppLaunches() {
        assertEquals(SpeechIntent.APP_LAUNCH, SpeechRecognitionPolicy.classifyIntent("Open YouTube"))
        assertEquals(SpeechIntent.APP_LAUNCH, SpeechRecognitionPolicy.classifyIntent("WhatsApp kholo"))
        assertEquals(SpeechIntent.CONVERSATION, SpeechRecognitionPolicy.classifyIntent("I like watching YouTube"))
        assertEquals(SpeechIntent.CONVERSATION, SpeechRecognitionPolicy.classifyIntent("YouTube please"))
        assertEquals(SpeechIntent.PHONE_ACTION, SpeechRecognitionPolicy.classifyIntent("Send message to Rahul"))
        assertEquals(SpeechIntent.APP_LAUNCH, SpeechRecognitionPolicy.classifyIntent("Open YouTube and search for cats"))
        assertEquals(SpeechIntent.APP_LAUNCH, SpeechRecognitionPolicy.classifyIntent("WhatsApp kholo aur message bhejo"))
        assertEquals(SpeechIntent.AMBIGUOUS, SpeechRecognitionPolicy.classifyIntent("open YouTube", 0.2f))
    }

    @Test
    fun vadUsesAdaptiveNoiseFloorAndRequiresTwoHundredMilliseconds() {
        assertEquals(0.02f, SpeechRecognitionPolicy.speechThreshold(0.001f, 1f), 0.0001f)
        assertEquals(0.12f, SpeechRecognitionPolicy.speechThreshold(0.04f, 1f), 0.0001f)
        assertEquals(false, SpeechRecognitionPolicy.hasEnoughVoicedAudio(3_199L))
        assertEquals(true, SpeechRecognitionPolicy.hasEnoughVoicedAudio(3_200L))
    }

    @Test
    fun normalizesOnlyKnownHinglishAppSpellings() {
        assertEquals("Open YouTube", SpeechRecognitionPolicy.normalizeContextHints("Open you tube"))
        assertEquals("WhatsApp kholo", SpeechRecognitionPolicy.normalizeContextHints("whats app kholo"))
        assertEquals("Open Instagram", SpeechRecognitionPolicy.normalizeContextHints("Open insta gram"))
        assertEquals("Open Zomatto", SpeechRecognitionPolicy.normalizeContextHints("Open Zomatto"))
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
    fun autoOfflineUsesMultilingualWhisperWhenInstalled() {
        assertEquals(SpeechRecognitionRoute.BUNDLED_OFFLINE_BILINGUAL, SpeechRecognitionPolicy.select(AiMode.OFFLINE, "auto", false, false, true))
    }

    @Test
    fun autoOfflineFallsBackOnlyToAndroidOnDeviceWhenWhisperIsMissing() {
        assertEquals(SpeechRecognitionRoute.ANDROID_ON_DEVICE, SpeechRecognitionPolicy.select(AiMode.OFFLINE, "auto", false, false, false))
    }

    @Test
    fun autoOnlineUsesBundledMultilingualModelWhenAvailable() {
        assertEquals(SpeechRecognitionRoute.BUNDLED_OFFLINE_BILINGUAL, SpeechRecognitionPolicy.select(AiMode.AUTO, "auto", false, false, true))
    }

    @Test
    fun autoOnlineWithoutBundledModelUsesGeneralRecognizer() {
        assertEquals(SpeechRecognitionRoute.GENERAL_ANDROID, SpeechRecognitionPolicy.select(AiMode.AUTO, "auto", false, false, false, networkAvailable = true))
    }

    @Test
    fun autoWithoutNetworkUsesAndroidOnDeviceAndNeverGeneralNetworkAsr() {
        assertEquals(SpeechRecognitionRoute.ANDROID_ON_DEVICE, SpeechRecognitionPolicy.select(AiMode.AUTO, "auto", false, false, false, networkAvailable = false))
    }

    @Test
    fun lockedAutoNeverStartsRecognition() {
        assertEquals(SpeechRecognitionRoute.UNAVAILABLE, SpeechRecognitionPolicy.select(AiMode.OFFLINE, "auto", true, false, true))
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
