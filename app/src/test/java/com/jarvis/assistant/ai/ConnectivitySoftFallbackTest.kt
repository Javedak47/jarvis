package com.jarvis.assistant.ai
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
class ConnectivitySoftFallbackTest {
 @Test fun onlyAutoMayUseUnvalidatedInternet() {
  assertTrue(Connectivity.shouldUseAutoSoftFallback(AiMode.AUTO, true, false))
  assertFalse(Connectivity.shouldUseAutoSoftFallback(AiMode.OFFLINE, true, false))
  assertFalse(Connectivity.shouldUseAutoSoftFallback(AiMode.ONLINE, true, false))
  assertFalse(Connectivity.shouldUseAutoSoftFallback(AiMode.AUTO, false, false))
  assertFalse(Connectivity.shouldUseAutoSoftFallback(AiMode.AUTO, true, true))
 }
}
