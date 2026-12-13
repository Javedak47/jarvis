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
        if (speechLanguage == "hi") {
            "The user prefers Hinglish only: naturally mix everyday Hindi and English in the same sentence, " +
                "using conversational Hinglish in Roman script by default. Do not reply in English-only or formal Hindi-only. " +
                "Keep app names, commands, URLs and technical identifiers unchanged. Understand Hindi, English and Hinglish input, " +
                "but respond in natural Hinglish unless the user explicitly requests another language."
        } else {
            "Always answer in natural Hinglish (a conversational mix of Hindi and English in Roman script), never English-only."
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
