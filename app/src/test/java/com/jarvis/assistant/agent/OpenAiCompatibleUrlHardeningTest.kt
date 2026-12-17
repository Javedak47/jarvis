package com.jarvis.assistant.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenAiCompatibleUrlHardeningTest {
    @Test fun normalizesV1AndTrailingSlashes() {
        assertEquals("https://api.example.com/v1/chat/completions", normalizeChatCompletionsUrl("https://api.example.com/v1/"))
        assertEquals("https://api.example.com/v1/chat/completions", normalizeChatCompletionsUrl("https://api.example.com/v1/v1///"))
    }

    @Test fun doesNotAppendExistingChatCompletionsSuffix() {
        assertEquals("https://api.example.com/v1/chat/completions",
            normalizeChatCompletionsUrl("https://api.example.com/v1/chat/completions///"))
    }

    @Test fun redactsSecretsAndTruncatesErrorText() {
        val safe = redactAndTruncateProviderErrorForLog(
            """{"api_key":"secret-value","message":"Bearer abc.def.ghi"}""", 200)
        assertTrue(safe.contains("[REDACTED]"))
        assertFalse(safe.contains("secret-value"))
        assertFalse(safe.contains("abc.def.ghi"))
        assertEquals(100, redactAndTruncateProviderErrorForLog("x".repeat(200), 100).length)
    }
}
