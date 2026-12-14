package com.jarvis.assistant.voice

import com.jarvis.assistant.ai.AiMode

internal enum class SpeechRecognitionRoute {
    BUNDLED_OFFLINE,
    BUNDLED_OFFLINE_HINDI,
    ANDROID_ON_DEVICE,
    GENERAL_ANDROID,
    UNAVAILABLE,
}

internal object SpeechRecognitionPolicy {
    fun select(
        aiMode: AiMode,
        language: String,
        locked: Boolean,
        bundledOfflineEnglishReady: Boolean,
        bundledOfflineHindiReady: Boolean = false,
    ): SpeechRecognitionRoute = when {
        language == "hi" && bundledOfflineHindiReady && aiMode != AiMode.ONLINE && !locked -> SpeechRecognitionRoute.BUNDLED_OFFLINE_HINDI
        bundledOfflineEnglishReady && language == "en" -> SpeechRecognitionRoute.BUNDLED_OFFLINE
        aiMode == AiMode.OFFLINE && language == "hi" && !locked -> SpeechRecognitionRoute.ANDROID_ON_DEVICE
        aiMode == AiMode.OFFLINE || locked -> SpeechRecognitionRoute.UNAVAILABLE
        else -> SpeechRecognitionRoute.GENERAL_ANDROID
    }
}
