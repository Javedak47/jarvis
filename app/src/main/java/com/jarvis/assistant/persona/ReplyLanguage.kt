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
    /** Locale used by Android's on-device TTS for the selected reply language. */
    fun voiceLocale(speechLanguage: String, phone: Locale = Locale.getDefault()): Locale =
        if (speechLanguage == "hi") Locale.forLanguageTag("hi-IN")
        else Locale.forLanguageTag(englishTag(phone))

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
