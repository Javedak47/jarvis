package com.jarvis.assistant.agent

/** A single-use approval tied to the action named by the question and the unchanged visible screen. */
internal class ActionConfirmation {
    private data class Grant(
        val kind: SensitiveActions.ActionKind,
        val screenFingerprint: String,
        val targetDescriptor: String,
    )

    private var pending: Grant? = null

    @Synchronized
    fun grant(question: String, answer: String?, screenFingerprint: String, targetDescriptor: String?) {
        val kind = SensitiveActions.kindForQuestion(question)
        // Gesture approvals are deliberately denied until the confirmation flow can bind the
        // user's yes to the exact gesture type, target/coordinates, direction and duration.
        // A generic "gesture" token is not a safe target: it can authorize a different action
        // on the same screen (for example, a swipe after asking about a long-press).
        pending = if (kind != null && kind != SensitiveActions.ActionKind.GESTURE &&
            SensitiveActions.isYes(answer) && screenFingerprint.isNotEmpty() &&
            !targetDescriptor.isNullOrBlank()
        ) {
            Grant(kind, screenFingerprint, targetDescriptor)
        } else null
    }

    /** Always consumes the grant, including on mismatch, so it can never authorize a second action. */
    @Synchronized
    fun consume(kind: SensitiveActions.ActionKind, currentFingerprint: String, currentTargetDescriptor: String?): Boolean {
        val grant = pending
        pending = null
        return grant != null && grant.kind == kind && grant.screenFingerprint == currentFingerprint &&
            currentFingerprint.isNotEmpty() && grant.targetDescriptor == currentTargetDescriptor &&
            !currentTargetDescriptor.isNullOrBlank()
    }

    @Synchronized
    fun invalidate() { pending = null }

    @Synchronized
    fun hasPending(): Boolean = pending != null
}
