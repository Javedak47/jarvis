package com.jarvis.assistant.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectivitySoftFallbackTest {
    @Test fun autoAndOnlineMayUseAnActiveUnvalidatedInternetNetwork() {
        // INTERNET is enough to attempt the provider request; VALIDATED may lag on mobile data.
        assertTrue(Connectivity.hasInternetForCloudRouting(AiMode.AUTO, hasInternetCapability = true))
        assertTrue(Connectivity.hasInternetForCloudRouting(AiMode.ONLINE, hasInternetCapability = true))
    }

    @Test fun offlineNeverUsesCloudEvenWhenInternetCapabilityExists() {
        assertFalse(Connectivity.hasInternetForCloudRouting(AiMode.OFFLINE, hasInternetCapability = true))
    }

    @Test fun noInternetCapabilityBlocksCloudInEveryMode() {
        assertFalse(Connectivity.hasInternetForCloudRouting(AiMode.AUTO, hasInternetCapability = false))
        assertFalse(Connectivity.hasInternetForCloudRouting(AiMode.ONLINE, hasInternetCapability = false))
        assertFalse(Connectivity.hasInternetForCloudRouting(AiMode.OFFLINE, hasInternetCapability = false))
    }
}
