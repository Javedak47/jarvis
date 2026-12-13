package com.jarvis.assistant.runtime

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.core.content.ContextCompat
import com.jarvis.assistant.Settings
import com.jarvis.assistant.accessibility.JarvisAccessibilityService
import com.jarvis.assistant.voice.WakeModel

/**
 * Runtime capability snapshot. These values describe what Android and this installation
 * can do right now; they deliberately do not infer support from the phone manufacturer.
 *
 * Chat readiness means that at least one usable model profile is configured. It does not
 * promise network reachability or provider uptime; those are checked when a request runs.
 */
data class DeviceCapabilities(
    val chatConfigured: Boolean,
    val textToSpeechAvailable: Boolean,
    val speechRecognitionAvailable: Boolean,
    val wakeWordAvailable: Boolean,
    val phoneControlActive: Boolean,
    val localModelReady: Boolean,
) {
    companion object {
        fun detect(
            context: Context,
            settings: Settings,
            runtime: EmbeddedRuntime,
        ): DeviceCapabilities {
            val app = context.applicationContext
            val microphoneGranted = ContextCompat.checkSelfPermission(
                app, Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED

            val chatConfigured = settings.modelsInOrder().any { profile ->
                val config = profile.toConfig()
                val endpointCanBeUsed = com.jarvis.assistant.ai.Endpoints.secure(config.baseUrl) ||
                    com.jarvis.assistant.ai.Endpoints.isLoopback(config.baseUrl)
                profile.model.isNotBlank() &&
                    endpointCanBeUsed &&
                    (!profile.preset.needsKey || config.apiKey.isNotBlank())
            }

            val ttsAvailable = runCatching {
                app.packageManager.resolveService(
                    Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE),
                    PackageManager.MATCH_DEFAULT_ONLY,
                ) != null
            }.getOrDefault(false)

            val speechAvailable = microphoneGranted && runCatching {
                SpeechRecognizer.isRecognitionAvailable(app)
            }.getOrDefault(false)

            // Report the installed keyword-model capability only. Actual listening still depends
            // on the foreground voice service being started and remaining active.
            val wakeWordAvailable = microphoneGranted && settings.wakeWordEnabled &&
                WakeModel.isInstalled(app)

            // Check the connected service instance, not the saved accessibility toggle:
            // Android/OEM restrictions can prevent the service from becoming active.
            val phoneControlActive = JarvisAccessibilityService.instance != null

            val localModelReady = runCatching { runtime.isSupported() && runtime.hasModel() }
                .getOrDefault(false)

            return DeviceCapabilities(
                chatConfigured = chatConfigured,
                textToSpeechAvailable = ttsAvailable,
                speechRecognitionAvailable = speechAvailable,
                wakeWordAvailable = wakeWordAvailable,
                phoneControlActive = phoneControlActive,
                localModelReady = localModelReady,
            )
        }
    }
}
