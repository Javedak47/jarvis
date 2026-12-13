package com.jarvis.assistant.voice

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** Android's built-in text-to-speech. Completion callbacks run on the main thread. */
class SystemVoice(context: Context) : VoiceEngine {
    private val main = Handler(Looper.getMainLooper())
    private val pending = ConcurrentHashMap<String, () -> Unit>()
    private var initDone = false
    private var ready = false
    private var generation = 0
    var playbackFailed = false
        private set
    var lastError: String? = null
        private set
    private val queued = mutableListOf<Pair<String, () -> Unit>>()

    /** The language to speak in. Left unset, Android uses its default voice, which on a phone set to Hindi is a Hindi voice. */
    @Volatile var locale: Locale? = null
    private var appliedLocale: Locale? = null

    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        main.post {
            initDone = true
            ready = status == TextToSpeech.SUCCESS
            if (!ready) {
                playbackFailed = true
                lastError = "Android system text-to-speech engine could not start."
            }
            queued.forEach { (t, cb) -> if (ready) speak(t, cb) else cb() }
            queued.clear()
        }
    }

    init {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) = finish(utteranceId)
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = finish(utteranceId, failed = true)
            override fun onError(utteranceId: String?, errorCode: Int) = finish(utteranceId, failed = true)
        })
    }

    private fun finish(id: String?, failed: Boolean = false) {
        val cb = id?.let { pending.remove(it) } ?: return
        main.post {
            playbackFailed = failed
            if (failed) lastError = "Android system text-to-speech playback failed."
            cb()
        }
    }

    override fun speak(text: String, onDone: () -> Unit) {
        val ticket = generation
        main.post {
            if (generation != ticket) return@post
            playbackFailed = false
            lastError = null
            if (!initDone) { queued += text to onDone; return@post }
            if (!ready) {
                playbackFailed = true
                lastError = "Android system text-to-speech engine is unavailable."
                onDone()
                return@post
            }
            locale?.takeIf { it != appliedLocale }?.let { wanted ->
                // Never silently speak Hindi text with the device's unrelated default voice. Some
                // Android TTS engines report success at initialization but have no Hindi voice data.
                val availability = runCatching { tts.isLanguageAvailable(wanted) }
                    .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
                if (availability < TextToSpeech.LANG_AVAILABLE) {
                    playbackFailed = true
                    lastError = "Requested voice data is not installed in Android text-to-speech settings."
                    onDone()
                    return@post
                }
                val selected = runCatching { tts.setLanguage(wanted) }
                    .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
                if (selected < TextToSpeech.LANG_AVAILABLE) {
                    playbackFailed = true
                    lastError = "Android could not activate the selected Hindi voice."
                    onDone()
                    return@post
                }
                appliedLocale = wanted
            }
            // Android TTS is the Hindi/device fallback for the single Ultron-inspired profile.
            // A lower pitch and slightly slower cadence give it a restrained, heavier delivery.
            runCatching {
                tts.setPitch(0.82f)
                tts.setSpeechRate(0.92f)
            }.onFailure { android.util.Log.w("SystemVoice", "Could not apply Ultron TTS styling", it) }
            val id = UUID.randomUUID().toString()
            pending[id] = onDone
            if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) == TextToSpeech.ERROR) finish(id, failed = true)
        }
    }

    /** Stops speaking. Callbacks for the interrupted speech are dropped. */
    fun stop() {
        generation++
        pending.clear()
        queued.clear()
        tts.stop()
    }

    override fun shutdown() {
        stop()
        tts.shutdown()
    }
}
