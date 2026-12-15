package com.jarvis.assistant.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectivityTest {
    @Test fun cloudRoutingAcceptsInternetCapabilityBeforeAndroidValidation() {
        assertTrue(Connectivity.hasInternetForCloudRouting(managerAvailable = true, hasInternetCapability = true))
    }

    @Test fun cloudRoutingRejectsMissingManagerOrInternetCapability() {
        assertFalse(Connectivity.hasInternetForCloudRouting(managerAvailable = false, hasInternetCapability = true))
        assertFalse(Connectivity.hasInternetForCloudRouting(managerAvailable = true, hasInternetCapability = false))
    }

    @Test fun unknownOrUnvalidatedNetworkFailsClosedForValidatedStatus() {
        assertFalse(Connectivity.isValidatedInternet(
            managerAvailable = false,
            hasInternetCapability = false,
            isValidated = false,
        ))
        assertFalse(Connectivity.isValidatedInternet(
            managerAvailable = true,
            hasInternetCapability = false,
            isValidated = false,
        ))
        assertFalse(Connectivity.isValidatedInternet(
            managerAvailable = true,
            hasInternetCapability = true,
            isValidated = false,
        ))
    }

    @Test fun onlyValidatedInternetIsOnline() {
        assertTrue(Connectivity.isValidatedInternet(
            managerAvailable = true,
            hasInternetCapability = true,
            isValidated = true,
        ))
    }
}
