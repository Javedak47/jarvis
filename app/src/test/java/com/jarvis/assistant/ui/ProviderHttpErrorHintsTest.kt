package com.jarvis.assistant.ui

import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderHttpErrorHintsTest {
    @Test
    fun modelNotFoundExplainsAccessAndDoesNotSuggestChangingModel() {
        val message = ProviderHttpErrorHints.describe(
            "HTTP 404 from OpenAI: {\"error\":{\"code\":\"model_not_found\"}}",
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
}
