package com.jarvis.assistant.persona

import com.jarvis.assistant.service.JarvisService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class ReplyLanguageTest {

    @Test
    fun englishIsAskedForByNameWhateverThePhoneLanguage() {
        assertEquals("en-IN", ReplyLanguage.recognizerTag("en", Locale("hi", "IN")))
        assertEquals("en-GB", ReplyLanguage.recognizerTag("en", Locale.UK))
        assertEquals("en-US", ReplyLanguage.recognizerTag("en", Locale("de", "DE")))
        assertEquals("en-US", ReplyLanguage.recognizerTag("en", Locale("en")))
    }

    @Test
    fun systemVoiceUsesTheSelectedReplyLanguage() {
        assertEquals(Locale.forLanguageTag("hi-IN"), ReplyLanguage.voiceLocale("hi", Locale.US))
        assertEquals(Locale.forLanguageTag("en-IN"), ReplyLanguage.voiceLocale("en", Locale("hi", "IN")))
        assertEquals(Locale.forLanguageTag("en-GB"), ReplyLanguage.voiceLocale("en", Locale.UK))
    }

    @Test
    fun hindiModeListensInHindi() {
        assertEquals("hi-IN", ReplyLanguage.recognizerTag("hi", Locale.US))
    }

    @Test
    fun hindiModeRequestsHindiOrNaturalHinglishReplies() {
        val en = JarvisService.chatPrompt("en")
        val hi = JarvisService.chatPrompt("hi")
        assertTrue(en.contains("Always answer in English"))
        assertTrue(hi.contains("natural Hindi"))
        assertTrue(hi.contains("natural Hinglish"))
        assertTrue(hi.contains("Devanagari"))
        assertFalse(hi.contains("always answer in English"))
    }
}
