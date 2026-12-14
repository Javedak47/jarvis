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

    fun mayTryModelFallback(irreversibleActionStarted: Boolean): Boolean =
        !irreversibleActionStarted

    fun retryBudget(error: RecoveryErrorKind): Int =
        if (error == RecoveryErrorKind.TRANSIENT) MAX_TRANSIENT_RETRIES else 0
}
