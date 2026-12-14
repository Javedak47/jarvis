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

    @Test fun afterSideEffectOnlyObservationAndNavigationMayContinue() {
        assertTrue(TaskRecoveryPolicy.mayContinueAfterSideEffect("look_at_screen"))
        assertTrue(TaskRecoveryPolicy.mayContinueAfterSideEffect("scroll"))
        assertTrue(TaskRecoveryPolicy.mayContinueAfterSideEffect("open_app"))
        assertFalse(TaskRecoveryPolicy.mayContinueAfterSideEffect("tap"))
        assertFalse(TaskRecoveryPolicy.mayContinueAfterSideEffect("tap_point"))
        assertFalse(TaskRecoveryPolicy.mayContinueAfterSideEffect("type_text"))
    }

    @Test fun unresolvedDurableSideEffectRequiresFreshConfirmation() {
        assertTrue(TaskRecoveryPolicy.requiresFreshConfirmation(pendingSideEffectIntent = true))
        assertFalse(TaskRecoveryPolicy.requiresFreshConfirmation(pendingSideEffectIntent = false))
    }

    @Test fun sideEffectsAreNeverAutomaticallyRetried() {
        assertFalse(TaskRecoveryPolicy.mayAutoRetrySideEffect())
    }

    @Test fun unresolvedIntentIsNotClearedWhenDispatchOutcomeIsNotSuccessful() {
        assertTrue(TaskRecoveryPolicy.didSideEffectReturnSuccess("Tapped [12]."))
        assertTrue(TaskRecoveryPolicy.didSideEffectReturnSuccess("Tapped point."))
        assertTrue(TaskRecoveryPolicy.didSideEffectReturnSuccess("Swiped."))
        assertFalse(TaskRecoveryPolicy.didSideEffectReturnSuccess("Tap failed."))
        assertFalse(TaskRecoveryPolicy.didSideEffectReturnSuccess("Swipe failed."))
        assertFalse(TaskRecoveryPolicy.didSideEffectReturnSuccess("Please review and complete that action on your phone."))
    }

    @Test fun retryBudgetIsBoundedAndOnlyForTransientFailures() {
        assertEquals(1, TaskRecoveryPolicy.retryBudget(RecoveryErrorKind.TRANSIENT))
        assertEquals(0, TaskRecoveryPolicy.retryBudget(RecoveryErrorKind.PERMANENT))
        assertEquals(0, TaskRecoveryPolicy.retryBudget(RecoveryErrorKind.UNKNOWN))
    }
}
