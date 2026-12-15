package com.jarvis.assistant.ai
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
class AuthenticationCircuitBreakerTest {
 @Test fun invalidKeyIsDemotedBehindGeminiFallback() {
  var now = 0L
  val breaker = CircuitBreaker({ now })
  breaker.authenticationFailure("bad-primary")
  val ordered = RoutePolicy.order(listOf(Candidate("bad-primary", false), Candidate("gemini", false)), AiMode.AUTO, true, TaskKind.CHAT, "नमस्ते", breaker)
  assertEquals(listOf("gemini", "bad-primary"), ordered.map { it.id })
  assertTrue(breaker.isOpen("bad-primary"))
  now += CircuitBreaker.AUTH_FAILURE_COOLDOWN_MS + 1
  assertFalse(breaker.isOpen("bad-primary"))
 }
}
