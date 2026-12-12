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
        pending = if (kind != null && SensitiveActions.isYes(answer) && screenFingerprint.isNotEmpty() && !targetDescriptor.isNullOrBlank()) {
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
