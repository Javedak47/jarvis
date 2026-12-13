package com.jarvis.assistant.ui

import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderHttpErrorHintsTest {
    @Test
    fun deprecatedModelExplainsThatUserMustChooseSupportedId() {
        val message = ProviderHttpErrorHints.describe(
            """HTTP 404 from OpenAI: {"error":{"message":"The model gpt-5 has been deprecated","code":"model_not_found"}}""",
            "OpenAI",
            "gpt-5",
        )
        assertTrue(message.contains("gpt-5"))
        assertTrue(message.contains("deprecated"))
        assertTrue(message.contains("did not switch models"))
    }

    @Test
    fun modelNotFoundExplainsAccessAndDoesNotSuggestChangingModel() {
        val message = ProviderHttpErrorHints.describe(
            """HTTP 404 from OpenAI: {"error":{"code":"model_not_found"}}""",
            "OpenAI",
            "gpt-5",
        )
        assertTrue(message.contains("gpt-5"))
        assertTrue(message.contains("API key/project"))
        assertTrue(message.contains("did not change"))
    }

    @Test
    fun unauthorizedErrorPointsToApiKey() {
        val message = ProviderHttpErrorHints.describe("HTTP 401 from OpenAI", "OpenAI", "gpt-5")
        assertTrue(message.contains("API key"))
    }

    @Test
    fun forbiddenErrorPointsToPermissions() {
        val message = ProviderHttpErrorHints.describe("HTTP 403 from OpenAI", "OpenAI", "gpt-5")
        assertTrue(message.contains("permissions"))
    }

    @Test
    fun rateLimitExplainsQuotaAndRetry() {
        val message = ProviderHttpErrorHints.describe("HTTP 429 from OpenAI", "OpenAI", "gpt-5")
        assertTrue(message.contains("rate-limited"))
        assertTrue(message.contains("quota"))
    }

    @Test
    fun providerServerErrorSuggestsRetryWithoutChangingSettings() {
        val message = ProviderHttpErrorHints.describe("HTTP 503 from OpenAI", "OpenAI", "gpt-5")
        assertTrue(message.contains("HTTP 503"))
        assertTrue(message.contains("did not change your settings"))
    }

    @Test
    fun timeoutExplainsNetworkRecovery() {
        val message = ProviderHttpErrorHints.describe("Socket timeout", "OpenAI", "gpt-5")
        assertTrue(message.contains("timed out"))
        assertTrue(message.contains("internet connection"))
    }
}
