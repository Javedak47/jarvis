package com.jarvis.assistant.agent

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class PhoneAgentTest {
    @Test
    fun cancellingRunImmediatelyCancelsItsAttachedInFlightSession() {
        val cancellation = AgentRequestCancellation()
        val cancelCalls = AtomicInteger()

        cancellation.attach { cancelCalls.incrementAndGet() }
        cancellation.cancel()

        assertEquals(1, cancelCalls.get())
        assertEquals(true, cancellation.isCancelled)
    }

    @Test
    fun cancellationBeforeSessionAttachmentCancelsSessionAsSoonAsItIsAttached() {
        val cancellation = AgentRequestCancellation()
        val cancelCalls = AtomicInteger()

        cancellation.cancel()
        cancellation.attach { cancelCalls.incrementAndGet() }

        assertEquals(1, cancelCalls.get())
    }
}
