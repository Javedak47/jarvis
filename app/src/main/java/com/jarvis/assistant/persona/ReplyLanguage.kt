package com.jarvis.assistant.persona

import java.util.Locale

/**
 * Controls the language used for recognition and model replies.
 * Hindi mode accepts Hindi/Hinglish input and asks the model to reply in Hindi or natural Hinglish.
 * Voice output still depends on the selected TTS engine and the languages installed on the phone.
 */
object ReplyLanguage {

    /** Instruction included with every model request. */
    fun instruction(speechLanguage: String): String =
        when (speechLanguage) {
            "hi" -> "Prefer natural Hindi, using Devanagari by default. If the user speaks Hinglish, reply naturally in Hinglish; " +
                "if the user switches to English, answer in English. Never force Hinglish or formal Hindi. Match the user's latest message " +
                "and code-switch naturally. Keep app names, commands, URLs and technical identifiers unchanged."
            "en" -> "Prefer natural English. If the user speaks Hindi or Hinglish, reply naturally in that language instead. " +
                "Detect the language of the latest user message and follow it; never force Hinglish. Keep app names, commands, URLs " +
                "and technical identifiers unchanged."
            else -> "Automatically detect whether the latest user message is Hindi, English, or Hinglish and reply in that same " +
                "language and script. Code-switch naturally when the user does. Never force Hinglish or translate app names, commands, " +
                "URLs, or technical identifiers."
        }

    /**
     * Language Google's recognizer listens for. English is requested explicitly because otherwise
     * the recognizer may follow the phone's system language.
     */
    /** Detect the language of the actual generated sentence for Auto-mode speech output. */
    fun detectReplyLanguage(text: String): String {
        if (text.any { it in '\u0900'..'\u097F' }) return "hi"
        val words = text.lowercase(Locale.ROOT).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotBlank() }
        val hindiSignals = setOf(
            "hai", "hain", "ho", "hoon", "hu", "kya", "kaise", "kyun", "kyu", "mujhe", "mera",
            "meri", "mere", "aap", "tum", "tumhe", "nahi", "nahin", "haan", "han", "batao",
            "bataiye", "kar", "karo", "karein", "chahiye", "acha", "achha", "theek", "thik",
            "aur", "mein", "ka", "ki", "ke", "ko", "se", "par", "wala", "wali", "kaam", "kaamyaab", "ho", "gaya", "gayi",
        )
        return if (words.count { it in hindiSignals } >= 1) "hi" else "en"
    }

    /** Locale used by Android TTS; Auto follows the actual reply, not the phone's default locale. */
    fun voiceLocale(speechLanguage: String, phone: Locale = Locale.getDefault()): Locale =
        if (speechLanguage == "hi") Locale.forLanguageTag("hi-IN")
        else Locale.forLanguageTag(englishTag(phone))

    fun voiceLocaleForReply(selectedLanguage: String, replyText: String, phone: Locale = Locale.getDefault()): Locale =
        voiceLocale(if (selectedLanguage == "auto") detectReplyLanguage(replyText) else selectedLanguage, phone)

    fun recognizerTag(speechLanguage: String, phone: Locale = Locale.getDefault()): String = when {
        speechLanguage == "hi" -> "hi-IN"
        else -> englishTag(phone)
    }

    /** English for the phone's region where that is a common variant, otherwise US English. */
    fun englishTag(phone: Locale = Locale.getDefault()): String = when {
        phone.language == "en" && phone.country.isNotEmpty() -> "en-${phone.country}"
        phone.country == "IN" -> "en-IN"
        else -> "en-US"
    }
}
