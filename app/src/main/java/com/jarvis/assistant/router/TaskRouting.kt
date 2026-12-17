package com.jarvis.assistant.router

/**
 * Decides whether a request is only a question or small talk (answered by the chat model, which streams its reply) or
 * something to do on the phone. In the first versions every request went to phone control, which can also answer
 * questions; later only requests starting with a known verb did, so "find a CCNA course on YouTube", "message mum" or
 * "check my notifications" went to a chat model that cannot touch the phone. Now phone control is the default again,
 * and only a plain question that mentions nothing on the phone goes to chat.
 */
object TaskRouting {
    private val OPENERS = setOf(
        "what", "whats", "who", "whos", "why", "how", "when", "where", "which", "whose", "is", "are", "was", "were",
        "do", "does", "did", "can", "could", "should", "would", "will", "tell", "explain", "define", "describe",
        "calculate", "translate", "summarize", "summarise", "write", "hello", "hi", "thanks", "thank", "good",
        "kya", "kaun", "kyun", "kyon", "kaise", "kab", "kahan", "kitna", "kitne", "kitni", "batao", "samjhao", "main",
    )

    // Short, target-less commands should ask a clarification in chat instead of guessing a phone action.
    private val CLARIFICATION_PHRASES = setOf("baat karo", "band karo", "online connect karo")

    /** Words that point at something on the phone: such a request needs phone control even when phrased as a question. */
    /** Hindi/English request endings that commonly introduce an explanation rather than a phone action. */
    private val CONVERSATION_CUES = setOf(
        "batao", "samjhao", "sunao", "suno", "explain", "define", "describe", "translate", "summarize", "summarise", "calculate",
    )

    private val PHONE_WORDS = setOf(
        "screen", "notification", "notifications", "message", "messages", "whatsapp", "telegram", "instagram", "facebook",
        "app", "apps", "settings", "setting", "youtube", "call", "calls", "contact", "contacts", "email", "emails", "mail",
        "gmail", "inbox", "photo", "photos", "picture", "pictures", "gallery", "camera", "alarm", "reminder", "calendar",
        "wifi", "bluetooth", "open", "play", "send", "text", "chat", "chats", "spotify", "maps", "chrome", "video",
        "videos", "song", "songs", "music", "download", "downloads", "install", "tap", "click", "scroll", "type",
        "phone", "volume", "brightness", "flashlight", "torch", "battery", "storage",
        // Current information is looked up on the phone (a search), not guessed by the chat model.
        "weather", "news", "score", "traffic", "price", "stock",
    )

    /** "messaged", "called", "playing": a phone word in any of its common forms. */
    private fun mentionsPhone(w: String) = w in PHONE_WORDS ||
        listOf("s", "d", "ed", "ing", "er").any { end -> w.endsWith(end) && w.dropLast(end.length) in PHONE_WORDS }

    /** True when [text] is a question or chat that needs nothing done on the phone. */
    fun isConversation(text: String): Boolean {
        val cleaned = Lexicon.clean(text)
        if (cleaned in CLARIFICATION_PHRASES) return true
        val words = cleaned.split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return false
        if (words.any(::mentionsPhone)) return false
        return words.first() in OPENERS || words.last() in CONVERSATION_CUES
    }
}
