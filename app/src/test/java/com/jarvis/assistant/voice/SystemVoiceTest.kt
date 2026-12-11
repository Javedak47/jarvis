package com.jarvis.assistant.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SystemVoiceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun failedSystemTtsInitializationIsReportedAndCompletesCallback() {
        val voice = SystemVoice(context)
        var completed = false
        voice.speak("नमस्ते") { completed = true }
        shadowOf(Looper.getMainLooper()).idle()
        val tts = ShadowTextToSpeech.getLastTextToSpeechInstance()
        assertNotNull(tts)
        shadowOf(tts!!).onInitListener.onInit(TextToSpeech.ERROR)
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(voice.playbackFailed)
        assertNotNull(voice.lastError)
        assertTrue(completed)
        voice.shutdown()
    }
}
