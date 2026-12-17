package com.jarvis.assistant.voice

import android.content.Context
import com.jarvis.assistant.CLOUD_VOICES
import com.jarvis.assistant.Settings
import com.jarvis.assistant.ai.AiMode
import com.jarvis.assistant.ai.Endpoints
import com.jarvis.assistant.persona.ReplyLanguage

interface VoiceEngine {
    /** Speak [text], replacing anything currently being said. [onDone] runs on the main thread. */
    fun speak(text: String, onDone: () -> Unit)
    fun shutdown()
}

/**
 * The voice Jarvis talks with: a cloud voice or Kokoro when one is selected and available,
 * otherwise Android's built-in voice. If a cloud voice fails (no internet, bad key), that sentence
 * is spoken locally instead, so Jarvis never goes silent. Settings are read on every call.
 */
class Speaker(context: Context, private val offlineOnly: Boolean = false) {
    private val app = context.applicationContext
    private val settings = Settings(app)
    private val system by lazy { SystemVoice(app) }
    private val cloud by lazy { CloudVoice() }
    private var usedSystem = false
    private var speakingWithSystem = false
    private var speakingWithKokoro = false
    val playbackFailed get() = (speakingWithSystem && system.playbackFailed) || (speakingWithKokoro && Kokoro.lastError != null)
    val canSpeakOffline get() = kokoroReady
    private var usedCloud = false
    private var configurationError: String? = null
    /** Whether the current speech can report its loudness (everything except Android's voice). */
    @Volatile private var measurable = false

    val usingKokoro get() = settings.voiceEngine == "kokoro" && kokoroReady

    private val kokoroReady get() = Kokoro.isInstalled(app) && !Kokoro.failed

    /** The cloud voice's settings, or null if a cloud voice isn't selected or has no key yet. */
    private fun cloudConfig() = CLOUD_VOICES.firstOrNull { it.id == settings.voiceEngine }?.let { preset ->
        settings.cloudVoice(preset.id).takeIf { !preset.needsKey || it.apiKey.isNotBlank() }
    }

    /** The last problem with the chosen voice, for Settings. */
    val lastError: String?
        get() = configurationError ?: when {
            usedSystem && system.playbackFailed -> system.lastError
            cloudConfig() != null || settings.voiceEngine in CLOUD_VOICES.map { it.id } -> cloud.lastError
            else -> Kokoro.lastError
        }

    /** Short, language-matched clarification used instead of acting on uncertain speech. */
    fun clarificationPrompt(): String = when (settings.speechLanguage) {
        "hi" -> "माफ़ कीजिए, मैं ठीक से समझ नहीं पाया। कृपया दोबारा बोलें।"
        "auto" -> "Sorry, samajh nahi aaya. Ek baar phir bolenge?"
        else -> "Sorry, I didn't catch that. Could you say it again?"
    }

    fun speak(text: String, onDone: () -> Unit = {}) = speak(text, null, onDone)

    /** [languageOverride] is the detected language of this generated sentence (used by Auto mode). */
    fun speak(text: String, languageOverride: String?, onDone: () -> Unit = {}) {
        val replyLanguage = languageOverride ?: if (settings.speechLanguage == "auto") ReplyLanguage.detectReplyLanguage(text) else settings.speechLanguage
        val config = cloudConfig()
        configurationError = null
        speakingWithSystem = false
        speakingWithKokoro = false
        if (offlineOnly) {
            // Kokoro's bundled voices are not Hindi voices. Use Android's on-device Hindi TTS
            // when Hindi is selected, even in offline-only mode.
            if (replyLanguage == "hi") {
                speakWithSystem(text, replyLanguage, onDone)
            } else if (kokoroReady) {
                speakingWithKokoro = true
                Kokoro.speak(app, text, settings.kokoroSpeaker, settings.voiceSpeed, onDone)
            } else {
                android.os.Handler(android.os.Looper.getMainLooper()).post(onDone)
            }
        } else if (settings.aiMode == AiMode.OFFLINE) {
            // No cloud voice offline, but never silence either: Kokoro, or Android's own voice when Kokoro can't speak.
            speakLocally(text, replyLanguage, onDone)
        } else if (config != null && Endpoints.secure(config.baseUrl) && replyLanguage != "hi") {
            usedCloud = true
            measurable = true
            cloud.speak(config, text, settings.voiceSpeed, onDone) { speakLocally(text, replyLanguage, onDone) }
        } else {
            if (config != null) configurationError = "Update the voice server address to use HTTPS."
            speakLocally(text, replyLanguage, onDone)
        }
    }

    private fun speakLocally(text: String, language: String, onDone: () -> Unit) {
        if (offlineOnly) {
            if (language == "hi") speakWithSystem(text, language, onDone)
            else if (kokoroReady) { speakingWithKokoro = true; Kokoro.speak(app, text, settings.kokoroSpeaker, settings.voiceSpeed, onDone) }
            else speakWithSystem(text, language, onDone)
            return
        }
        // Kokoro is English-only; Hindi and Hinglish use Android's Hindi voice.
        if (language != "hi" && kokoroReady && settings.voiceEngine != "system") {
            measurable = true
            speakingWithKokoro = true
            // If Kokoro fails on this sentence (it could not load, or ran out of memory), Android's voice says it instead.
            Kokoro.speak(app, text, settings.kokoroSpeaker, settings.voiceSpeed, onDone) { speakWithSystem(text, language, onDone) }
        } else {
            speakWithSystem(text, language, onDone)
        }
    }

    private fun speakWithSystem(text: String, language: String, onDone: () -> Unit) {
        usedSystem = true
        speakingWithKokoro = false
        speakingWithSystem = true
        measurable = false
        // Match the selected reply language. Android uses its default voice only if the
        // requested language is unavailable on the device.
        system.locale = ReplyLanguage.voiceLocale(language)
        system.speak(text, onDone)
    }

    /**
     * Says that [text] will be spoken straight after the current speech, so the voice can make it
     * meanwhile. Only Kokoro uses this; the other voices start quickly enough without it.
     */
    fun prepare(text: String) {
        if (cloudConfig() == null && kokoroReady && settings.voiceEngine != "system") {
            Kokoro.prepare(app, text, settings.kokoroSpeaker, settings.voiceSpeed)
        }
    }

    /** Load the voice now so the next reply starts without delay. */
    fun warmUp() { if (usingKokoro) Kokoro.warmUp(app) }

    fun stop() {
        Kokoro.stop() // stops the shared speaker output, whichever voice is using it
        if (usedCloud) cloud.stop()
        if (usedSystem) system.stop()
    }

    /** Loudness of the speech playing now (0..1), or null if this voice can't tell. */
    fun level(): Float? = if (measurable) AudioOut.level() else null

    fun shutdown() {
        stop()
        if (usedSystem) system.shutdown()
    }
}
