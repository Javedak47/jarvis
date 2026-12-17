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
    fun autoTtsDetectsActualReplyLanguageAndCodeSwitching() {
        assertTrue(ReplyLanguage.detectReplyLanguage("नमस्ते, मैं आपकी मदद कर सकता हूँ") == "hi")
        assertTrue(ReplyLanguage.detectReplyLanguage("Aap kaise hain?") == "hi")
        assertTrue(ReplyLanguage.detectReplyLanguage("Hello, how can I help you?") == "en")
        assertTrue(ReplyLanguage.voiceLocaleForReply("auto", "नमस्ते", Locale.US) == Locale.forLanguageTag("hi-IN"))
        assertTrue(ReplyLanguage.voiceLocaleForReply("auto", "Hello there", Locale("hi", "IN")) == Locale.forLanguageTag("en-IN"))
        assertTrue(ReplyLanguage.voiceLocaleForReply("hi", "Hello there", Locale.US) == Locale.forLanguageTag("hi-IN"))
    }

    @Test
    fun hindiModeListensInHindi() {
        assertTrue(ReplyLanguage.recognizerTag("hi", Locale.US) == "hi-IN")
    }

    @Test
    fun autoVoiceLocaleFollowsHindiEnglishAndRomanHinglishReplies() {
        assertTrue(ReplyLanguage.voiceLocaleForReply("auto", "Aapka kaam ho gaya, now open WhatsApp", Locale.US) == Locale.forLanguageTag("hi-IN"))
        assertTrue(ReplyLanguage.voiceLocaleForReply("auto", "Your kaam is complete", Locale.US) == Locale.forLanguageTag("hi-IN"))
        assertTrue(ReplyLanguage.voiceLocaleForReply("auto", "Your task is complete.", Locale("hi", "IN")) == Locale.forLanguageTag("en-IN"))
    }

    @Test
    fun repliesFollowTheLatestUserLanguageInsteadOfForcingHinglish() {
        val english = ReplyLanguage.instruction("en")
        val hindi = ReplyLanguage.instruction("hi")
        val automatic = ReplyLanguage.instruction("auto")

        assertTrue(english.contains("Prefer natural English"))
        assertTrue(english.contains("never force Hinglish"))
        assertTrue(hindi.contains("Prefer natural Hindi"))
        assertTrue(hindi.contains("if the user switches to English"))
        assertTrue(automatic.contains("Automatically detect"))
        assertTrue(automatic.contains("same language and script"))
        listOf(english, hindi, automatic).forEach { assertFalse(it.contains("Hinglish only")) }
    }
}
