package com.jarvis.assistant.agent

import com.jarvis.assistant.ai.CircuitBreaker
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneAgentAuthenticationTest {
    @Test
    fun both401And403AreAuthenticationFailuresAndAllowBackupBeforeSideEffects() {
        val unauthorized = ProviderAuthenticationException("Provider", "invalid key", 401)
        val forbidden = ProviderAuthenticationException("Provider", "access denied", 403)

        assertTrue(PhoneAgentAuthPolicy.isAuthenticationFailure(unauthorized))
        assertTrue(PhoneAgentAuthPolicy.isAuthenticationFailure(forbidden))
        assertTrue(PhoneAgentAuthPolicy.shouldTryBackup(irreversibleActionStarted = false))
        assertFalse(PhoneAgentAuthPolicy.shouldTryBackup(irreversibleActionStarted = true))
    }

    @Test
    fun authenticationFailureCooldownIsFifteenMinutes() {
        var now = 0L
        val breaker = CircuitBreaker({ now })
        breaker.authenticationFailure("phone-agent-provider")

        assertTrue(breaker.isOpen("phone-agent-provider"))
        now = CircuitBreaker.AUTH_FAILURE_COOLDOWN_MS - 1
        assertTrue(breaker.isOpen("phone-agent-provider"))
        now += 1
        assertFalse(breaker.isOpen("phone-agent-provider"))
    }
}
