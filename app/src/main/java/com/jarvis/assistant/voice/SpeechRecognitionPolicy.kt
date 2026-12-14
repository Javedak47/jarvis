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
    /**
     * Rejects recognizer output that is too weak to trust. Android confidence is optional on some
     * providers; when absent, conservative transcript-shape checks still apply.
     */
    fun acceptsTranscript(raw: String, confidence: Float? = null): Boolean {
        val text = raw.trim()
        if (confidence != null && confidence != UNAVAILABLE_CONFIDENCE &&
            (!confidence.isFinite() || confidence < MIN_CONFIDENCE)) return false
        if (text.length !in MIN_TRANSCRIPT_LENGTH..MAX_TRANSCRIPT_LENGTH) return false
        val words = text.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty() || words.size > MAX_TRANSCRIPT_WORDS) return false
        val meaningful = text.count { it.isLetterOrDigit() }
        if (meaningful < MIN_MEANINGFUL_CHARACTERS) return false
        if (words.any { it.length > MAX_WORD_LENGTH }) return false
        // Repeated fragments are a common symptom of noise/decoder instability.
        if (words.size >= 4 && words.distinct().size.toFloat() / words.size < MIN_UNIQUE_WORD_RATIO) return false
        return true
    }

    private const val MIN_CONFIDENCE = 0.55f
    private const val UNAVAILABLE_CONFIDENCE = -1f
    private const val MIN_TRANSCRIPT_LENGTH = 3
    private const val MAX_TRANSCRIPT_LENGTH = 180
    private const val MIN_MEANINGFUL_CHARACTERS = 3
    private const val MAX_TRANSCRIPT_WORDS = 18
    private const val MAX_WORD_LENGTH = 28
    private const val MIN_UNIQUE_WORD_RATIO = 0.35f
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
