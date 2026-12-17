package com.jarvis.assistant.voice

import com.jarvis.assistant.ai.AiMode

internal enum class SpeechRecognitionRoute {
    BUNDLED_OFFLINE,
    BUNDLED_OFFLINE_HINDI,
    BUNDLED_OFFLINE_BILINGUAL,
    ANDROID_ON_DEVICE,
    GENERAL_ANDROID,
    UNAVAILABLE,
}

internal enum class SpeechIntent { APP_LAUNCH, PHONE_ACTION, AGENT_TASK, CONVERSATION, AMBIGUOUS }

internal object SpeechRecognitionPolicy {
    /**
     * Rejects recognizer output that is too weak to trust. Android confidence is optional on some
     * providers; when absent, conservative transcript-shape checks still apply.
     */
    fun acceptsTranscript(raw: String, confidence: Float? = null, recentlySpoken: String? = null): Boolean {
        val text = raw.trim()
        if (confidence != null && confidence != UNAVAILABLE_CONFIDENCE &&
            (!confidence.isFinite() || confidence < MIN_CONFIDENCE)) return false
        if (text.length !in MIN_TRANSCRIPT_LENGTH..MAX_TRANSCRIPT_LENGTH) return false
        val words = text.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty() || words.size > MAX_TRANSCRIPT_WORDS) return false
        if (recentlySpoken?.let { isEchoTranscript(text, it) } == true) return false
        if (words.size == 1 && words[0].length <= 4 && words[0] !in KNOWN_SINGLE_WORD_COMMANDS) return false
        val meaningful = text.count { ch ->
            ch.isLetterOrDigit() || Character.getType(ch) in setOf(
                Character.NON_SPACING_MARK.toInt(),
                Character.COMBINING_SPACING_MARK.toInt(),
                Character.ENCLOSING_MARK.toInt(),
            )
        }
        if (meaningful < MIN_MEANINGFUL_CHARACTERS) return false
        if (words.any { it.length > MAX_WORD_LENGTH }) return false
        // Repeated fragments are a common symptom of noise/decoder instability.
        if (words.size >= 4 && words.distinct().size.toFloat() / words.size < MIN_UNIQUE_WORD_RATIO) return false
        return true
    }

    /** Selects any reliable utterance, including ordinary conversation; task routing decides what may act on the phone. */
    fun selectTranscript(alternatives: List<String>, confidenceScores: FloatArray? = null, recentlySpoken: String? = null): String? =
        alternatives.withIndex().firstOrNull { (index, text) ->
            acceptsTranscript(text, confidenceScores?.getOrNull(index), recentlySpoken)
        }?.value

    /** Rejects a transcript that substantially repeats Jarvis's most recent TTS sentence. */
    fun isEchoTranscript(heard: String, spoken: String): Boolean {
        val normalize: (String) -> List<String> = { value ->
            value.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 2 }.distinct()
        }
        val heardWords = normalize(heard)
        val spokenWords = normalize(spoken)
        if (heardWords.isEmpty() || spokenWords.isEmpty()) return false
        val overlap = heardWords.count { it in spokenWords }.toFloat() / heardWords.size
        return heardWords.size >= 2 && overlap >= ECHO_OVERLAP_THRESHOLD
    }

    private val KNOWN_SINGLE_WORD_COMMANDS = setOf(
        "stop", "wait", "cancel", "pause", "yes", "no", "help",
        "रुको", "बंद", "हाँ", "नहीं", "मदद", "खोलो", "चलाओ"
    )
    private const val ECHO_OVERLAP_THRESHOLD = 0.8f
    internal const val POST_TTS_ECHO_COOLDOWN_MS = 700L
    internal const val TTS_WAKE_MIN_RMS = 0.08f
    internal fun isTtsWakeCandidate(rms: Float): Boolean = rms.isFinite() && rms >= TTS_WAKE_MIN_RMS

    private val explicitLaunch = Regex(
        """^(?:hey\s+jarvis[, ]*)?(?:please\s+)?(?:open|launch|start|go to|switch to)\s+(?:the\s+)?[\p{L}\p{N}][\p{L}\p{N} ._-]*?(?:\s+(?:and|then|aur|phir)\b.*)?$""",
        RegexOption.IGNORE_CASE,
    )
    private val explicitHindiLaunch = Regex(
        """^[\p{L}\p{N}][\p{L}\p{N} ._-]*?\s+(?:kholo|khol do|khol de|chalao|chala do)(?:\s+(?:aur|phir)\b.*)?$""",
        RegexOption.IGNORE_CASE,
    )

    /** Only a complete imperative launch phrase can pass the app-launch intent gate. */
    fun classifyIntent(raw: String, confidence: Float? = null): SpeechIntent {
        if (!acceptsTranscript(raw, confidence)) return SpeechIntent.AMBIGUOUS
        val text = raw.trim()
        return when {
            explicitLaunch.matches(text) || explicitHindiLaunch.matches(text) -> SpeechIntent.APP_LAUNCH
            Regex("""(?i)\b(call|send|message|pay|dial)\b|कॉल|भेज|पेमेंट""").containsMatchIn(text) -> SpeechIntent.PHONE_ACTION
            Regex("""(?i)\b(open|launch|start|tap|click|scroll|swipe|search|find|navigate|switch|press)\b|खोलो|खोल दो|दबाओ""").containsMatchIn(text) -> SpeechIntent.AGENT_TASK
            else -> SpeechIntent.CONVERSATION
        }
    }

    /**
     * Small, deterministic India-market vocabulary correction after decoding. This is deliberately
     * limited to unambiguous token spellings; it is not fuzzy app matching or a replacement for ASR.
     */
    fun normalizeContextHints(raw: String): String {
        val replacements = listOf(
            Regex("(?i)\\byou\\s+tube\\b") to "YouTube",
            Regex("(?i)\\bwhat'?s\\s+app\\b") to "WhatsApp",
            Regex("(?i)\\bwhats\\s+app\\b") to "WhatsApp",
            Regex("(?i)\\binsta\\s+gram\\b") to "Instagram",
            Regex("यूट्यूब") to "YouTube",
            Regex("व्हाट्सएप") to "WhatsApp",
        )
        return replacements.fold(raw) { text, (pattern, replacement) -> pattern.replace(text, replacement) }
    }

    /** Adaptive room-noise threshold with a bounded user sensitivity multiplier. */
    fun speechThreshold(noiseFloor: Float, gain: Float, sensitivity: Float = 1f, adaptive: Boolean = true): Float {
        val safeSensitivity = sensitivity.takeIf { it.isFinite() }?.coerceIn(0.5f, 2f) ?: 1f
        val learnedFloor = if (adaptive) noiseFloor.coerceAtLeast(0f) * gain.coerceAtLeast(0f) * NOISE_MULTIPLIER else 0f
        return (maxOf(MIN_SPEECH_LEVEL, learnedFloor) / safeSensitivity).coerceIn(0.008f, 0.12f)
    }

    /** Follow-up capture is bounded and never extends itself on silence. */
    fun followUpWindowMs(enabled: Boolean): Long = if (enabled) FOLLOW_UP_WINDOW_MS else 0L
    const val FOLLOW_UP_WINDOW_MS = 6_000L

    fun hasEnoughVoicedAudio(samples: Long): Boolean = samples >= MIN_VOICED_SAMPLES

    private const val MIN_SPEECH_LEVEL = 0.02f
    private const val NOISE_MULTIPLIER = 3f
    private const val MIN_VOICED_SAMPLES = 3_200L
    private const val MIN_CONFIDENCE = 0.55f
    private const val UNAVAILABLE_CONFIDENCE = -1f
    private const val MIN_TRANSCRIPT_LENGTH = 3
    private const val MAX_TRANSCRIPT_LENGTH = 180
    private const val MIN_MEANINGFUL_CHARACTERS = 3
    private const val MAX_TRANSCRIPT_WORDS = 18
    private const val MAX_WORD_LENGTH = 28
    private const val MIN_UNIQUE_WORD_RATIO = 0.35f
    // networkAvailable means validated internet; AUTO must not use the general recognizer offline.
    fun select(
        aiMode: AiMode,
        language: String,
        locked: Boolean,
        bundledOfflineEnglishReady: Boolean,
        bundledOfflineHindiReady: Boolean = false,
        networkAvailable: Boolean = true,
    ): SpeechRecognitionRoute = when {
        locked -> SpeechRecognitionRoute.UNAVAILABLE
        // The bundled Whisper model is multilingual (empty language = per-utterance detection).
        language == "auto" && bundledOfflineHindiReady && aiMode != AiMode.ONLINE -> SpeechRecognitionRoute.BUNDLED_OFFLINE_BILINGUAL
        language == "hi" && bundledOfflineHindiReady && aiMode != AiMode.ONLINE -> SpeechRecognitionRoute.BUNDLED_OFFLINE_HINDI
        language == "en" && bundledOfflineEnglishReady -> SpeechRecognitionRoute.BUNDLED_OFFLINE
        // OFFLINE may use Android's on-device recognizer as a limited fallback, never its network recognizer.
        aiMode == AiMode.OFFLINE && language in setOf("hi", "auto") -> SpeechRecognitionRoute.ANDROID_ON_DEVICE
        aiMode == AiMode.OFFLINE -> SpeechRecognitionRoute.UNAVAILABLE
        aiMode == AiMode.AUTO && !networkAvailable -> SpeechRecognitionRoute.ANDROID_ON_DEVICE
        else -> SpeechRecognitionRoute.GENERAL_ANDROID
    }
}
