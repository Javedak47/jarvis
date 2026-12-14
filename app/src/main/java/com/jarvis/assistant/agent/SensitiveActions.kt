package com.jarvis.assistant.agent

/** Known navigation labels and explicit spoken affirmations for app-generated confirmation prompts. */
object SensitiveActions {
    enum class ActionKind { SEND, CALL, PAYMENT, DELETE, SHARE, POST, GESTURE, UNKNOWN }

    const val MANUAL = "Please review and complete that action on your phone."
    private val navigationLabels = setOf("search", "back", "home", "menu", "close", "next page", "previous page",
        "खोजें", "वापस", "मेन्यू")
    private val safeLabels = setOf(
        "messages", "calls", "sender name", "type a message", "view your location settings",
        "settings", "profile", "chats", "contacts", "inbox", "notifications", "explore",
        "open", "view", "edit", "select", "choose", "cancel", "dismiss", "photos", "camera",
        "gallery", "files", "documents", "videos", "music", "downloads", "more",
    )

    private val send = Regex("""\b(send|reply)\b|भेज|जवाब|उत्तर भेज""", RegexOption.IGNORE_CASE)
    private val call = Regex("""\b(call|dial)\b|कॉल|फोन करें""", RegexOption.IGNORE_CASE)
    private val payment = Regex("""\b(pay|payment|transfer|purchase|buy|order|subscribe|subscription|checkout|upgrade|renew|recharge|send money|send funds)\b|भुगतान|पैसे भेज|ट्रांसफर|स्थानांतरण|ऑर्डर|आदेश दें|खरीद|रिचार्ज""", RegexOption.IGNORE_CASE)
    private val sensitivePayload = Regex("""\b(password|passcode|otp|one[- ]time code|bank details|card details|account number|private key|secret|confidential|personal data|aadhaar|aadhar|pan number)\b|पासवर्ड|ओटीपी|गुप्त जानकारी|बैंक विवरण|कार्ड विवरण|आधार नंबर|पैन नंबर""", RegexOption.IGNORE_CASE)
    private val delete = Regex("""\b(delete|remove|erase|trash)\b|हटाएं|हटाएँ|मिटाएं|मिटाएँ""", RegexOption.IGNORE_CASE)
    private val share = Regex("""\bshare\b|साझा|शेयर""", RegexOption.IGNORE_CASE)
    private val post = Regex("""\b(post|publish|tweet)\b|प्रकाशित|पोस्ट""", RegexOption.IGNORE_CASE)
    private val gesture = Regex("""\b(swipe|long[ -]press)\b|स्वाइप|लंबा दबाएं""", RegexOption.IGNORE_CASE)
    private val genericRisk = Regex(
        """\b(confirm|continue|proceed|done|finish|approve|accept|allow|enable|authorize|submit|save|okay|ok|next|complete|button|control|unknown|connect account|link account|grant access|sign in|log in|start trial|activate)\b|जारी रखें|आगे बढ़ें|पुष्टि|स्वीकार|अनुमति दें|सक्षम|सबमिट|सहेजें|हो गया|ठीक है|खाता जोड़ें""",
        RegexOption.IGNORE_CASE,
    )
    private val negativeQuestion = Regex("""\b(not|don't|do not|never|no)\b|नहीं|मत""", RegexOption.IGNORE_CASE)
    private val affirmative = setOf("yes", "yeah", "yep", "yup", "sure", "ok", "okay", "confirm", "confirmed",
        "go ahead", "yes go ahead", "yeah go ahead", "do it", "send it", "ok send it", "haan", "han", "ha",
        "theek hai", "thik hai", "kar do", "bhej do", "हाँ", "हां", "ठीक है", "कर दो", "भेज दो", "हां कर दो")

    fun kindForLabel(label: String): ActionKind? {
        val value = label.trim().lowercase()
        if (value.isEmpty()) return ActionKind.UNKNOWN
        if (value in navigationLabels || value in safeLabels || looksLikeSearch(value)) return null
        return when {
            call.containsMatchIn(value) -> ActionKind.CALL
            payment.containsMatchIn(value) -> ActionKind.PAYMENT
            sensitivePayload.containsMatchIn(value) -> ActionKind.UNKNOWN
            delete.containsMatchIn(value) -> ActionKind.DELETE
            share.containsMatchIn(value) -> ActionKind.SHARE
            post.containsMatchIn(value) -> ActionKind.POST
            gesture.containsMatchIn(value) -> ActionKind.GESTURE
            // A direct spoken instruction to send an ordinary message/reply is authorization.
            // Do not add a second confirmation merely because the app's button says Send or Reply.
            send.containsMatchIn(value) -> null
            genericRisk.containsMatchIn(value) -> ActionKind.UNKNOWN
            else -> null
        }
    }

    /** Only an affirmative answer to a question naming the same sensitive action grants consent. */
    fun kindForQuestion(question: String): ActionKind? {
        if (negativeQuestion.containsMatchIn(question)) return null
        if (gesture.containsMatchIn(question)) return ActionKind.GESTURE
        return kindForLabel(question)
    }

    /** True for an ordinary message/reply button; callers still verify the recipient and visible send result. */
    fun isOrdinarySendLabel(label: String): Boolean = send.containsMatchIn(label.trim())

    /** Recovery can require consent for ordinary Send without changing its normal one-command behavior. */
    fun labelMatchesActionKind(kind: ActionKind, label: String): Boolean =
        if (kind == ActionKind.SEND) isOrdinarySendLabel(label) else kindForLabel(label) == kind

    /** Reclassifies an ordinary Send control only when a recovery approval explicitly names SEND. */
    fun kindForConfirmation(label: String, approvedKind: ActionKind?): ActionKind? =
        if (approvedKind == ActionKind.SEND && isOrdinarySendLabel(label)) ActionKind.SEND else kindForLabel(label)

    /** Unlabeled and high-impact commit/action controls fail closed; ordinary message sending is user-authorized. */
    fun needsConfirmation(label: String): Boolean = kindForLabel(label) != null

    /** Consent only authorizes the same freshly observed action kind; stale or changed labels fail closed. */
    fun confirmationMatches(
        currentKind: ActionKind?,
        approvedKind: ActionKind?,
        confirmed: Boolean,
    ): Boolean = if (currentKind == null && approvedKind == null) true
    else confirmed && currentKind == approvedKind

    /** A raw horizontal swipe can archive/delete items in other apps; only scrollable-node actions may do that. */
    fun canFallbackScroll(direction: String): Boolean = direction == "up" || direction == "down"

    fun canNavigate(label: String, editable: Boolean): Boolean =
        (editable && !needsConfirmation(label)) || label.trim().lowercase() in navigationLabels

    /** True for a search box (by its id, hint or label), where Enter only searches. */
    fun isSearchField(node: android.view.accessibility.AccessibilityNodeInfo): Boolean {
        val hint = if (android.os.Build.VERSION.SDK_INT >= 26) node.hintText?.toString().orEmpty() else ""
        val words = listOf(node.viewIdResourceName.orEmpty(), hint, node.contentDescription?.toString().orEmpty())
        return words.any { looksLikeSearch(it) }
    }

    /** "search_edit_text", "Search YouTube", "खोजें": the field searches. */
    fun looksLikeSearch(text: String): Boolean = SEARCH.containsMatchIn(text)
    private val SEARCH = Regex("""search|query|find|खोज""", RegexOption.IGNORE_CASE)

    fun canPressEnter(isSearchField: Boolean): Boolean = isSearchField

    /** True only for a clear yes. Anything unclear, or containing a no, counts as "not confirmed". */
    fun isYes(answer: String?): Boolean {
        return answer?.trim()?.trimEnd('.', '!', '?')?.lowercase()?.replace(Regex("\\s+"), " ") in affirmative
    }
}
