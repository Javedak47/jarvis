package com.jarvis.assistant.service

import com.jarvis.assistant.tasks.TaskType

/**
 * Keeps the model-task execution boundary explicit and independently testable:
 * CHAT never probes Accessibility or invokes the phone runner; PHONE checks the
 * OS service before attempting to acquire the screen or run a phone action.
 */
internal object ModelTaskDispatch {
    fun <T> run(
        type: TaskType,
        phoneAvailable: () -> Boolean,
        phoneUnavailable: () -> T,
        phone: () -> T,
        chat: () -> T,
    ): T = when {
        type != TaskType.PHONE -> chat()
        !phoneAvailable() -> phoneUnavailable()
        else -> phone()
    }
}

/**
 * A phone-control run is bound to the exact AccessibilityService instance that started it.
 * A disconnect/reconnect creates a different instance; never reuse the stale service object.
 */
internal object AccessibilitySessionGuard {
    fun <T : Any> isCurrent(expected: T, current: T?): Boolean = current === expected
}
