package com.jarvis.assistant.ai

import android.net.NetworkCapabilities
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectivityTest {
    @Test fun unknownOrUnvalidatedNetworkFailsClosed() {
        assertFalse(Connectivity.isValidatedInternet(managerAvailable = false, capabilities = null))
        assertFalse(Connectivity.isValidatedInternet(managerAvailable = true, capabilities = null))
        val internetOnly = NetworkCapabilities().apply {
            addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
        assertFalse(Connectivity.isValidatedInternet(managerAvailable = true, capabilities = internetOnly))
    }

    @Test fun onlyValidatedInternetIsOnline() {
        val validated = NetworkCapabilities().apply {
            addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }
        assertTrue(Connectivity.isValidatedInternet(managerAvailable = true, capabilities = validated))
    }
}
