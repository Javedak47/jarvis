package com.jarvis.assistant.persona

import com.jarvis.assistant.service.JarvisService
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class ReplyLanguageTest {

    @Test
    fun englishIsAskedForByNameWhateverThePhoneLanguage() {
        assertTrue(ReplyLanguage.recognizerTag("en", Locale("hi", "IN")) == "en-IN")
        assertTrue(ReplyLanguage.recognizerTag("en", Locale.UK) == "en-GB")
        assertTrue(ReplyLanguage.recognizerTag("en", Locale("de", "DE")) == "en-US")
        assertTrue(ReplyLanguage.recognizerTag("en", Locale("en")) == "en-US")
    }

    @Test
    fun systemVoiceUsesTheSelectedReplyLanguage() {
        assertTrue(ReplyLanguage.voiceLocale("hi", Locale.US) == Locale.forLanguageTag("hi-IN"))
        assertTrue(ReplyLanguage.voiceLocale("en", Locale("hi", "IN")) == Locale.forLanguageTag("en-IN"))
        assertTrue(ReplyLanguage.voiceLocale("en", Locale.UK) == Locale.forLanguageTag("en-GB"))
    }

    @Test
    fun hindiModeListensInHindi() {
        assertTrue(ReplyLanguage.recognizerTag("hi", Locale.US) == "hi-IN")
    }

    @Test
    fun everyReplyModeRequestsNaturalHinglishNotEnglishOnlyOrFormalHindiOnly() {
        val englishModePrompt = JarvisService.chatPrompt("en")
        val hindiModePrompt = JarvisService.chatPrompt("hi")

        listOf(englishModePrompt, hindiModePrompt).forEach { prompt ->
            assertTrue(prompt.contains("natural Hinglish"))
            assertTrue(prompt.contains("Roman script"))
            assertTrue(prompt.contains("never English-only"))
            assertFalse(prompt.contains("Always answer in English"))
        }

        assertTrue(hindiModePrompt.contains("Hinglish only"))
        assertTrue(hindiModePrompt.contains("Do not reply in English-only"))
        assertTrue(hindiModePrompt.contains("formal Hindi-only"))
        assertFalse(hindiModePrompt.contains("Devanagari"))
    }
}
