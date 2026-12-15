package com.jarvis.assistant.service

import android.os.PowerManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThermalInferencePolicyTest {
    @Test fun throttlesNewLocalInferenceAtModerateAndAbove() {
        assertFalse(ThermalInferencePolicy.shouldThrottle(PowerManager.THERMAL_STATUS_NONE))
        assertFalse(ThermalInferencePolicy.shouldThrottle(PowerManager.THERMAL_STATUS_LIGHT))
        assertTrue(ThermalInferencePolicy.shouldThrottle(PowerManager.THERMAL_STATUS_MODERATE))
        assertTrue(ThermalInferencePolicy.shouldThrottle(PowerManager.THERMAL_STATUS_SEVERE))
        assertTrue(ThermalInferencePolicy.shouldThrottle(PowerManager.THERMAL_STATUS_CRITICAL))
    }
}
