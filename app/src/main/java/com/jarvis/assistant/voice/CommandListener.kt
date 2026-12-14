package com.jarvis.assistant.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.jarvis.assistant.router.AlternativePicker
import com.jarvis.assistant.router.FastCommandRouter
import com.jarvis.assistant.router.MemoryIntentParser
import com.jarvis.assistant.tasks.TaskControl

/** One-shot transcription of what the user says after the wake word. Must be used on the main thread. */
class CommandListener(private val context: Context) {
    private var recognizer: SpeechRecognizer? = null

    fun listen(onResult: (String?) -> Unit) = listen(null, onResult)

    /**
     * [language] is a BCP-47 tag such as "hi-IN". Android's Hindi recognizer may understand Hinglish
     * (English words inside Hindi sentences) and may return Devanagari or Roman letters; the command router accepts both.
     */
    fun listen(language: String?, onResult: (String?) -> Unit) = listenWithMode(language, onDeviceOnly = false, onResult = onResult)

    /**
     * Uses Android's on-device recognizer only. This never falls back to a network recognizer;
     * Android must have an offline speech service and the requested language pack installed.
     */
    fun listenOnDevice(language: String, onResult: (String?) -> Unit) =
        listenWithMode(language, onDeviceOnly = true, onResult = onResult)

    private fun listenWithMode(language: String?, onDeviceOnly: Boolean, onResult: (String?) -> Unit) {
        cancel()
        val available = if (onDeviceOnly) {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        } else {
            SpeechRecognizer.isRecognitionAvailable(context)
        }
        if (!available) { onResult(null); return }
        val r = runCatching {
            // Keep the API-31 call inside an explicit SDK guard so lint can verify minSdk 26 safety.
            if (onDeviceOnly && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            } else {
                SpeechRecognizer.createSpeechRecognizer(context)
            }
        }.getOrElse {
            onResult(null)
            return
        }
        recognizer = r
        var delivered = false
        fun deliver(text: String?) {
            if (delivered || recognizer !== r) return
            delivered = true
            runCatching { r.destroy() }
            if (recognizer === r) recognizer = null
            onResult(text)
        }
        r.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                // Take the first alternative Jarvis can act on, not just the recognizer's first guess.
                val alternatives = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val confidence = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
                val picked = AlternativePicker.pick(alternatives) { text ->
                    val index = alternatives.indexOf(text)
                    val score = confidence?.getOrNull(index)
                    SpeechRecognitionPolicy.acceptsTranscript(text, score) &&
                        (FastCommandRouter.parse(text) != null || MemoryIntentParser.parse(text) != null || TaskControl.parse(text) != null)
                }
                deliver(picked?.let(SpeechRecognitionPolicy::normalizeContextHints))
            }
            override fun onError(error: Int) = deliver(null)
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            // The same pause as offline listening: a breath between the steps of one request doesn't end it.
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, VoiceInput.END_OF_SPEECH_MS)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, VoiceInput.END_OF_SPEECH_MS)
        // Android 13+ speech providers may use these strings as decoding bias.
        // Older providers ignore this optional extra; transcript validation remains authoritative.
        if (Build.VERSION.SDK_INT >= 33) {
            intent.putStringArrayListExtra(
                "android.speech.extra.BIASING_STRINGS",
                ArrayList(HindiSpeechModel.CONTEXT_HINTS),
            )
        }
        if (language != null) {
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language)
        }
        try {
            r.startListening(intent)
        } catch (e: RuntimeException) {
            android.util.Log.w("CommandListener", "Speech recognizer failed to start", e)
            deliver(null)
        }
    }

    fun cancel() {
        val current = recognizer
        recognizer = null
        runCatching { current?.cancel() }
        runCatching { current?.destroy() }
    }
}
