package com.jarvis.assistant.voice

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class CommandListenerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun recognizerUsesHindiIndiaAsPrimaryLocale() {
        assertEquals("hi-IN", CommandListener.RECOGNIZER_LOCALE)
    }

    @Test
    fun onDeviceRecognitionDoesNotFallBackOnAndroidVersionsBeforeS() {
        var callbacks = 0
        var result: String? = "not-called"
        CommandListener(context).listenOnDevice("hi-IN") {
            callbacks++
            result = it
        }
        assertEquals(1, callbacks)
        assertNull(result)
    }
}
