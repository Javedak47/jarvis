package com.jarvis.assistant.ui
import com.jarvis.assistant.ai.Endpoints
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
class CustomRemoteCredentialPolicyTest {
 @Test fun customRemoteNeedsKeyButLoopbackDoesNot() {
  assertTrue(customRemoteRequiresApiKey("https://integrate.api.nvidia.com/v1"))
  assertTrue(customRemoteRequiresApiKey("https://192.168.1.5:1234/v1"))
  assertFalse(customRemoteRequiresApiKey("http://localhost:8080/v1"))
  assertFalse(customRemoteRequiresApiKey("http://127.0.0.1:8080/v1"))
 }
}
