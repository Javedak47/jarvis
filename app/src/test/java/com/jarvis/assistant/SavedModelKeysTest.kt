package com.jarvis.assistant

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SavedModelKeysTest {

    private fun savedByOlderVersion() = JSONObject()
        .put("id", "g").put("name", "Gemini").put("provider", "gemini")
        .put("base", "https://generativelanguage.googleapis.com/v1beta/openai")
        .put("key", "dummy-key").put("model", "gemini-2.5-flash").put("effort", "medium")

    @Test
    fun aModelSavedBeforeKeysWereBoundKeepsItsKey() {
        // Dropping it made a working Gemini setup answer "Google Gemini has no API key" after the update.
        assertEquals("dummy-key", ModelProfile.fromJson(savedByOlderVersion()).toConfig().apiKey)
    }

    @Test
    fun itsKeyStillNeverGoesToAnotherAddress() {
        val moved = savedByOlderVersion().put("base", "https://other.example/v1beta/openai")
        assertEquals("", ModelProfile.fromJson(moved).toConfig().apiKey)
    }

    @Test
    fun newGeminiModelsPickTheirModelThemselves() {
        assertEquals("auto", PROVIDERS.first { it.id == "gemini" }.defaultModel)
    }

    @Test
    fun openAiUsesTheCurrentSupportedChatCompletionsDefault() {
        assertEquals("gpt-6.2-sol", PROVIDERS.first { it.id == "openai" }.defaultModel)
    }

    @Test
    fun retiredOpenAiModelsMigrateAndCustomIdsStayUntouched() {
        assertEquals("gpt-6.2-sol", ModelProfile.migrateModelId("openai", "gpt-5"))
        assertEquals("gpt-6.2-sol", ModelProfile.migrateModelId("openai", "gpt-5-2025-08-07"))
        assertEquals("gpt-6.1-terra", ModelProfile.migrateModelId("openai", "gpt-5-mini"))
        assertEquals("gpt-6-luna", ModelProfile.migrateModelId("openai", "gpt-5-nano"))
        assertEquals("gpt-6.2-sol", ModelProfile.migrateModelId("openai", "gpt-5-pro"))
        assertEquals("gpt-5.5", ModelProfile.migrateModelId("openai", "gpt-5.5"))
        assertEquals("gpt-5", ModelProfile.migrateModelId("custom", "gpt-5"))
    }

    @Test
    fun retiredGeminiModelMigratesToPerKeyAutoSelection() {
        assertEquals("auto", ModelProfile.migrateModelId("gemini", "gemini-4-argon"))
        assertEquals("auto", ModelProfile.migrateModelId("gemini", "models/gemini-4-argon"))
        assertEquals("gemini-2.5-flash", ModelProfile.migrateModelId("gemini", "gemini-2.5-flash"))
    }

    @Test
    fun retiredGroqModelsMigrateToCurrentProductionModels() {
        assertEquals("openai/gpt-oss-120b", ModelProfile.migrateModelId("groq", "llama-3.3-70b-versatile"))
        assertEquals("openai/gpt-oss-20b", ModelProfile.migrateModelId("groq", "llama-3.1-8b-instant"))
        assertEquals("groq/compound", ModelProfile.migrateModelId("groq", "groq/compound"))
        assertEquals("groq/compound-mini", ModelProfile.migrateModelId("groq", "groq/compound-mini"))
        assertEquals("qwen/qwen3.8-27b", ModelProfile.migrateModelId("groq", "qwen/qwen3.6-27b"))
        assertEquals("llama-3.3-70b-versatile", ModelProfile.migrateModelId("custom", "llama-3.3-70b-versatile"))
    }

    @Test
    fun groqDefaultUsesCurrentProductionModel() {
        assertEquals("openai/gpt-oss-120b", PROVIDERS.first { it.id == "groq" }.defaultModel)
    }
}
