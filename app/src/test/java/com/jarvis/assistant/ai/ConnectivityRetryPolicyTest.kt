package com.jarvis.assistant.ai
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
class ConnectivityRetryPolicyTest {
 @Test fun retriesOnlyOneValidatedCloudTransportFailure() {
  assertTrue(Connectivity.shouldRetryCloudCall(false,false,true,0))
  assertFalse(Connectivity.shouldRetryCloudCall(false,false,true,1))
  assertFalse(Connectivity.shouldRetryCloudCall(false,false,false,0))
  assertFalse(Connectivity.shouldRetryCloudCall(true,false,true,0))
  assertFalse(Connectivity.shouldRetryCloudCall(false,true,true,0))
  assertEquals(1_000L, Connectivity.NETWORK_RECHECK_DELAY_MS)
 }
}