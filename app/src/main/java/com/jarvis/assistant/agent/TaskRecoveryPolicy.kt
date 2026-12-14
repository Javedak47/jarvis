package com.jarvis.assistant.agent

/**
 * Fail-closed recovery rules for phone automation.
 *
 * Navigation can be re-observed and continued. A side effect (send, call, payment,
 * deletion, external share) is never automatically repeated because a timeout or
 * process/model failure cannot prove whether the first attempt completed.
 */
enum class RecoveryStepKind { SAFE_NAVIGATION, SENSITIVE_SIDE_EFFECT, UNKNOWN }

enum class RecoveryErrorKind { TRANSIENT, PERMANENT, UNKNOWN }

object TaskRecoveryPolicy {
    const val MAX_TRANSIENT_RETRIES = 1

    fun mayAutoResume(step: RecoveryStepKind): Boolean =
        step == RecoveryStepKind.SAFE_NAVIGATION

    /** An unresolved durable intent means the previous action's outcome is unknown. */
    fun requiresFreshConfirmation(pendingSideEffectIntent: Boolean): Boolean = pendingSideEffectIntent

    /** Side effects are never automatically replayed, even when a retryable error occurred. */
    fun mayAutoRetrySideEffect(): Boolean = false

    /** Clear the durable intent only for an explicit successful Accessibility dispatch result. */
    fun didSideEffectReturnSuccess(result: String): Boolean =
        result.startsWith("Tapped [") || result == "Tapped point." || result == "Swiped."

    fun mayTryModelFallback(irreversibleActionStarted: Boolean): Boolean =
        !irreversibleActionStarted

    /** After an uncertain side effect, allow observation and navigation only; never another input/action. */
    fun mayContinueAfterSideEffect(toolName: String): Boolean =
        toolName in setOf("open_app", "scroll", "wait", "look_at_screen", "press_key")

    fun retryBudget(error: RecoveryErrorKind): Int =
        if (error == RecoveryErrorKind.TRANSIENT) MAX_TRANSIENT_RETRIES else 0
}
