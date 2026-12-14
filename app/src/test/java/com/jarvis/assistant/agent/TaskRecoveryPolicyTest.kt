package com.jarvis.assistant.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskRecoveryPolicyTest {
    @Test fun onlySafeNavigationCanAutoResume() {
        assertTrue(TaskRecoveryPolicy.mayAutoResume(RecoveryStepKind.SAFE_NAVIGATION))
        assertFalse(TaskRecoveryPolicy.mayAutoResume(RecoveryStepKind.SENSITIVE_SIDE_EFFECT))
        assertFalse(TaskRecoveryPolicy.mayAutoResume(RecoveryStepKind.UNKNOWN))
    }

    @Test fun sideEffectAttemptBlocksModelFallback() {
        assertTrue(TaskRecoveryPolicy.mayTryModelFallback(irreversibleActionStarted = false))
        assertFalse(TaskRecoveryPolicy.mayTryModelFallback(irreversibleActionStarted = true))
    }

    @Test fun retryBudgetIsBoundedAndOnlyForTransientFailures() {
        assertEquals(1, TaskRecoveryPolicy.retryBudget(RecoveryErrorKind.TRANSIENT))
        assertEquals(0, TaskRecoveryPolicy.retryBudget(RecoveryErrorKind.PERMANENT))
        assertEquals(0, TaskRecoveryPolicy.retryBudget(RecoveryErrorKind.UNKNOWN))
    }
}
