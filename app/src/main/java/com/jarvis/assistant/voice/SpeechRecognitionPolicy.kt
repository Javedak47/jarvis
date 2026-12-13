package com.jarvis.assistant.voice

import com.jarvis.assistant.ai.AiMode

/** Selects the speech recognizer without silently crossing the user's network/privacy mode. */
internal enum class SpeechRecognitionRoute {
    BUNDLED_OFFLINE,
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
    ): SpeechRecognitionRoute = when {
        bundledOfflineEnglishReady && language == "en" -> SpeechRecognitionRoute.BUNDLED_OFFLINE
        aiMode == AiMode.OFFLINE && language == "hi" && !locked -> SpeechRecognitionRoute.ANDROID_ON_DEVICE
        aiMode == AiMode.OFFLINE || locked -> SpeechRecognitionRoute.UNAVAILABLE
        else -> SpeechRecognitionRoute.GENERAL_ANDROID
    }
}
