package com.jarvis.assistant.ai

import com.jarvis.assistant.ModelProfile
import org.junit.Assert.assertEquals
import org.junit.Test

class AiRouterPolicyTest {
    private val cloud = ModelProfile(id = "cloud-primary", name = "Groq", providerId = "groq",
        baseUrl = "https://api.groq.com/openai/v1", apiKey = "key", model = "llama")
    private val local = ModelProfile(id = "local-secondary", name = "Local", providerId = "custom",
        baseUrl = "http://127.0.0.1:1234/v1", apiKey = "", model = "local")

    @Test fun ollamaAndLmStudioPresetsRemainAvailableButAreAdvancedOnly() {
        assertEquals(true, com.jarvis.assistant.PROVIDERS.first { it.id == "ollama" }.advancedOnly)
        assertEquals(true, com.jarvis.assistant.PROVIDERS.first { it.id == "lmstudio" }.advancedOnly)
    }

    @Test fun offlineFiltersCloudBeforeApplyingFallbackLimit() {
        assertEquals(listOf(local), selectSavedProfiles(listOf(cloud, local), AiMode.OFFLINE, online = false, fallbackEnabled = false))
    }

    @Test fun autoWithoutInternetFiltersCloudBeforeApplyingFallbackLimit() {
        assertEquals(listOf(local), selectSavedProfiles(listOf(cloud, local), AiMode.AUTO, online = false, fallbackEnabled = false))
    }

    @Test fun autoOnlineWithoutFallbackUsesOnlyOnDeviceLocalProfile() {
        assertEquals(listOf(local), selectSavedProfiles(listOf(cloud, local), AiMode.AUTO, online = true, fallbackEnabled = false))
    }

    @Test fun autoOnlineWithoutFallbackNeverSelectsCloudWhenNoLocalProfileExists() {
        assertEquals(emptyList<ModelProfile>(), selectSavedProfiles(listOf(cloud), AiMode.AUTO, online = true, fallbackEnabled = false))
    }

    @Test fun onlineModeWithoutInternetFiltersCloudBeforeApplyingFallbackLimit() {
        assertEquals(listOf(local), selectSavedProfiles(listOf(cloud, local), AiMode.ONLINE, online = false, fallbackEnabled = false))
    }

    @Test fun onlineFallbackDisabledKeepsOnlyPrimarySavedProfile() {
        assertEquals(listOf(cloud), selectSavedProfiles(listOf(cloud, local), AiMode.ONLINE, online = true, fallbackEnabled = false))
    }

    @Test fun offlineWithNoOnDeviceLoopbackProfileDoesNotKeepCloudOrLanProfile() {
        val lan = local.copy(baseUrl = "http://192.168.1.9:11434/v1")
        assertEquals(emptyList<ModelProfile>(), selectSavedProfiles(listOf(cloud, lan), AiMode.OFFLINE, online = false, fallbackEnabled = true))
    }
}


class BuiltinModelPreparationTest {
    @org.junit.Test fun missingLocalModelIsPreparedEvenWhenCloudProfilesMayExist() {
        org.junit.Assert.assertTrue(shouldAttemptBuiltinDownload(hasModel = false))
    }

    @org.junit.Test fun installedLocalModelIsNotDownloadedAgain() {
        org.junit.Assert.assertFalse(shouldAttemptBuiltinDownload(hasModel = true))
    }
}
