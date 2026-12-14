package com.jarvis.assistant

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsCredentialPolicyTest {
    @Test fun remoteCustomProfileRequiresKeyAtPersistenceBoundary() {
        val remoteWithoutKey = ModelProfile(name = "NVIDIA", providerId = "custom",
            baseUrl = "https://integrate.api.nvidia.com/v1", apiKey = "", model = "nvidia/model")
        val loopbackWithoutKey = remoteWithoutKey.copy(baseUrl = "http://127.0.0.1:8080/v1")
        val remoteWithKey = remoteWithoutKey.copy(apiKey = "test-key")
        assertTrue(customRemoteKeyMissing(remoteWithoutKey))
        assertFalse(customRemoteKeyMissing(loopbackWithoutKey))
        assertFalse(customRemoteKeyMissing(remoteWithKey))
    }
}
