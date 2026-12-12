package com.jarvis.assistant.ai

import android.net.NetworkCapabilities
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectivityTest {
    @Test fun unknownOrUnvalidatedNetworkFailsClosed() {
        assertFalse(Connectivity.isValidatedInternet(managerAvailable = false, capabilities = null))
        assertFalse(Connectivity.isValidatedInternet(managerAvailable = true, capabilities = null))
        val internetOnly = NetworkCapabilities.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        assertFalse(Connectivity.isValidatedInternet(managerAvailable = true, capabilities = internetOnly))
    }

    @Test fun onlyValidatedInternetIsOnline() {
        val validated = NetworkCapabilities.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            .build()
        assertTrue(Connectivity.isValidatedInternet(managerAvailable = true, capabilities = validated))
    }
}
