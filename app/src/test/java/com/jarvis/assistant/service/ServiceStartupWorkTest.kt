package com.jarvis.assistant.service

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.Executor

class ServiceStartupWorkTest {
    @Test
    fun startupWorkIsQueuedInsteadOfRunningOnCallingThread() {
        val queued = mutableListOf<Runnable>()
        var calls = 0

        ServiceStartupWork.schedule(Executor { queued += it }, { true }) { calls++ }

        assertEquals(0, calls)
        assertEquals(1, queued.size)
        queued.single().run()
        assertEquals(1, calls)
    }

    @Test
    fun queuedStartupWorkIsSkippedAfterServiceBecomesInactive() {
        val queued = mutableListOf<Runnable>()
        var active = true
        var calls = 0

        ServiceStartupWork.schedule(Executor { queued += it }, { active }) { calls++ }
        active = false
        queued.single().run()

        assertEquals(0, calls)
    }
}
