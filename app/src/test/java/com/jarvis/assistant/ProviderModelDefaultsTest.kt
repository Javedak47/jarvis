package com.jarvis.assistant

import org.junit.Assert.assertEquals
import org.junit.Test

class ProviderModelDefaultsTest {
    @Test fun providerPresetsUseRequestedDefaults() {
        val defaults = PROVIDERS.associate { it.id to it.defaultModel }
        assertEquals("auto", defaults["gemini"])
        assertEquals("openrouter/free", defaults["openrouter"])
        assertEquals("llama-3.3-70b-versatile", defaults["groq"])
        assertEquals("claude-sonnet-4-6", defaults["anthropic"])
        assertEquals("gpt-4o-mini", defaults["openai"])
        assertEquals("meta/llama-3.3-70b-instruct", defaults["nvidia"])
        assertEquals("https://integrate.api.nvidia.com/v1", PROVIDERS.first { it.id == "nvidia" }.defaultBaseUrl)
    }

    @Test fun legacyOpenAiAndClaudeIdsMigrateToRequestedDefaults() {
        assertEquals("gpt-4o-mini", ModelProfile.migrateModelId("openai", "gpt-6.2-sol"))
        assertEquals("gpt-4o-mini", ModelProfile.migrateModelId("openai", "gpt-6.1-terra"))
        assertEquals("claude-sonnet-4-6", ModelProfile.migrateModelId("anthropic", "claude-opus-5"))
        assertEquals("claude-sonnet-4-6", ModelProfile.migrateModelId("anthropic", "claude-sonnet-5-5"))
    }
}
