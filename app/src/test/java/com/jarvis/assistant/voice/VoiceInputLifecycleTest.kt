package com.jarvis.assistant.voice

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VoiceInputLifecycleTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun timedOutStopDoesNotStartASecondMicrophoneWorkerAndReleasePreventsRestart() {
        val started = CountDownLatch(1)
        val allowExit = CountDownLatch(1)
        val exited = CountDownLatch(1)
        val starts = AtomicInteger()
        val voice = VoiceInput(context, {}, VoiceInputTestWorker {
            starts.incrementAndGet()
            started.countDown()
            try {
                allowExit.await(10, TimeUnit.SECONDS)
            } finally {
                exited.countDown()
            }
        })

        voice.start()
        assertTrue("worker should start", started.await(2, TimeUnit.SECONDS))

        // stop() times out while the worker is deliberately held open.
        voice.stop()
        assertFalse("stop clears the listening state", voice.isListening)
        voice.start()
        assertEquals("a live worker must retain microphone ownership", 1, starts.get())

        // release() must not allow a replacement worker while the old worker still owns resources.
        voice.release()
        voice.start()
        assertEquals("released input must never restart", 1, starts.get())

        allowExit.countDown()
        assertTrue("held worker should exit", exited.await(2, TimeUnit.SECONDS))
        voice.start()
        assertEquals(1, starts.get())
    }

    @Test
    fun stopSignalsRecorderBeforeJoiningWorker() {
        val workerStarted = CountDownLatch(1)
        val recorderStopped = CountDownLatch(1)
        val workerExited = CountDownLatch(1)
        val voice = VoiceInput(context, {}, VoiceInputTestWorker(
            run = {
                workerStarted.countDown()
                try {
                    assertTrue("stop should unblock the simulated audio read", recorderStopped.await(2, TimeUnit.SECONDS))
                } finally {
                    workerExited.countDown()
                }
            },
            onStop = { recorderStopped.countDown() },
        ))

        voice.start()
        assertTrue(workerStarted.await(2, TimeUnit.SECONDS))
        voice.stop()
        assertTrue("worker should exit after recorder stop is signalled", workerExited.await(2, TimeUnit.SECONDS))
        assertFalse(voice.isListening)
        voice.release()
    }

    @Test
    fun aNormallyStoppedWorkerCanBeStartedAgain() {
        val firstStarted = CountDownLatch(1)
        val secondStarted = CountDownLatch(1)
        val finishFirst = CountDownLatch(1)
        val finishSecond = CountDownLatch(1)
        val starts = AtomicInteger()
        val voice = VoiceInput(context, {}, VoiceInputTestWorker {
            when (starts.incrementAndGet()) {
                1 -> {
                    firstStarted.countDown()
                    finishFirst.await(5, TimeUnit.SECONDS)
                }
                2 -> {
                    secondStarted.countDown()
                    finishSecond.await(5, TimeUnit.SECONDS)
                }
            }
        })

        voice.start()
        assertTrue("first worker should start", firstStarted.await(2, TimeUnit.SECONDS))
        finishFirst.countDown()
        voice.stop()

        voice.start()
        assertTrue("second worker should start after the first exits", secondStarted.await(2, TimeUnit.SECONDS))
        assertEquals(2, starts.get())

        finishSecond.countDown()
        voice.release()
    }
}
