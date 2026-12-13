package com.jarvis.assistant.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EndpointsTest {
    @Test fun acceptsOnlyHttpsForRemoteEndpoints() {
        assertTrue(Endpoints.secure("https://api.example.com/v1"))
        assertFalse(Endpoints.isLoopback("http://api.example.com/v1"))
        assertFalse(Endpoints.secure("http://192.168.1.20:11434"))
    }

    @Test fun loopbackAllowListMatchesAndroidNetworkSecurityConfig() {
        assertTrue(Endpoints.isLoopback("http://localhost:11434"))
        assertTrue(Endpoints.isLoopback("http://127.0.0.1:11434"))
        // Other 127/8 and IPv6 loopback literals are intentionally rejected:
        // Android's manifest allow-list permits only localhost and 127.0.0.1.
        assertFalse(Endpoints.isLoopback("http://127.12.34.56:11434"))
        assertFalse(Endpoints.isLoopback("http://[::1]:11434"))
        assertFalse(Endpoints.isLoopback("http://127.0.0.999:11434"))
        assertFalse(Endpoints.isLoopback("http://128.0.0.1:11434"))
    }

    @Test fun rejectsCredentialsAndQueryFromSecureEndpointClassification() {
        assertFalse(Endpoints.secure("https://user:pass@example.com/v1"))
        assertFalse(Endpoints.secure("https://example.com/v1?token=secret"))
    }
}
