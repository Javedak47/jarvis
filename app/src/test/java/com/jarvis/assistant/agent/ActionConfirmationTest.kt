package com.jarvis.assistant.agent

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionConfirmationTest {
    @Test fun approvalExpiresAfterThirtySecondsAndCannotBeReused() {
        var now = 1_000L
        val gate = ActionConfirmation { now }
        gate.grant("May I delete this item for Alex?", "yes", "screen-a", "delete-button-a")
        now += ActionConfirmation.MAX_AGE_MILLIS + 1
        assertFalse(gate.consume(SensitiveActions.ActionKind.DELETE, "screen-a", "delete-button-a"))
        assertFalse(gate.hasPending())
        assertFalse(gate.consume(SensitiveActions.ActionKind.DELETE, "screen-a", "delete-button-a"))
    }

    @Test fun approvalCanBeUsedAtExpiryBoundary() {
        var now = 1_000L
        val gate = ActionConfirmation { now }
        gate.grant("May I delete this item for Alex?", "yes", "screen-a", "delete-button-a")
        now += ActionConfirmation.MAX_AGE_MILLIS
        assertTrue(gate.consume(SensitiveActions.ActionKind.DELETE, "screen-a", "delete-button-a"))
    }

    @Test fun approvalRejectsClockMovingBackwards() {
        var now = 2_000L
        val gate = ActionConfirmation { now }
        gate.grant("May I delete this item for Alex?", "yes", "screen-a", "delete-button-a")
        now = 1_999L
        assertFalse(gate.consume(SensitiveActions.ActionKind.DELETE, "screen-a", "delete-button-a"))
    }

    @Test fun approvalIsOneShotAndBoundToActionAndScreen() {
        val gate = ActionConfirmation { 1_000L }
        gate.grant("May I delete this item for Alex?", "yes", "screen-a", "delete-button-a")
        assertTrue(gate.consume(SensitiveActions.ActionKind.DELETE, "screen-a", "delete-button-a"))
        assertFalse(gate.consume(SensitiveActions.ActionKind.DELETE, "screen-a", "delete-button-a"))
    }

    @Test fun mismatchedActionOrChangedScreenConsumesApproval() {
        val wrongAction = ActionConfirmation { 1_000L }
        wrongAction.grant("May I delete this item?", "yes", "screen-a", "delete-button-a")
        assertFalse(wrongAction.consume(SensitiveActions.ActionKind.CALL, "screen-a", "delete-button-a"))
        assertFalse(wrongAction.consume(SensitiveActions.ActionKind.DELETE, "screen-a", "delete-button-a"))

        val changedScreen = ActionConfirmation { 1_000L }
        changedScreen.grant("May I call Alex?", "yes", "screen-a", "call-button-a")
        assertFalse(changedScreen.consume(SensitiveActions.ActionKind.CALL, "screen-b", "call-button-a"))
        assertFalse(changedScreen.consume(SensitiveActions.ActionKind.CALL, "screen-a", "call-button-a"))
    }

    @Test fun approvalCannotBeUsedOnAnotherControlOnTheSameScreen() {
        val gate = ActionConfirmation { 1_000L }
        gate.grant("May I delete this item for Alex?", "yes", "screen-a", "delete-button-a")
        assertFalse(gate.consume(SensitiveActions.ActionKind.DELETE, "screen-a", "delete-button-b"))
        assertFalse(gate.consume(SensitiveActions.ActionKind.DELETE, "screen-a", "delete-button-a"))
    }

    @Test fun invalidationClearsApprovalAtTaskBoundary() {
        val gate = ActionConfirmation { 1_000L }
        gate.grant("May I delete this item for Alex?", "yes", "screen-a", "delete-button-a")
        assertTrue(gate.hasPending())
        gate.invalidate()
        assertFalse(gate.consume(SensitiveActions.ActionKind.DELETE, "screen-a", "delete-button-a"))
    }

    @Test fun ordinaryMessageDoesNotCreateASecondConfirmationGrant() {
        val gate = ActionConfirmation { 1_000L }
        gate.grant("May I send this ordinary message to Alex?", "yes", "screen-a", "send-button-a")
        assertFalse(gate.hasPending())
        assertFalse(gate.consume(SensitiveActions.ActionKind.SEND, "screen-a", "send-button-a"))
    }

    @Test fun ordinarySendRequiresExplicitRecoveryOnlyApproval() {
        val gate = ActionConfirmation { 1_000L }
        gate.grant("May I send this message to Alex?", "yes", "screen-a", "send-button-a")
        assertFalse(gate.hasPending())

        gate.grant(
            "May I send this message to Alex?",
            "yes",
            "screen-a",
            "send-button-a",
            allowOrdinarySend = true,
        )
        assertTrue(gate.consume(SensitiveActions.ActionKind.SEND, "screen-a", "send-button-a"))
        assertFalse(gate.consume(SensitiveActions.ActionKind.SEND, "screen-a", "send-button-a"))
    }

    @Test fun genericGestureApprovalIsRejectedUntilItCanBeBoundToExactAction() {
        val gate = ActionConfirmation { 1_000L }
        gate.grant("May I perform a swipe gesture?", "yes", "screen-a", "gesture")
        assertFalse(gate.hasPending())
        assertFalse(gate.consume(SensitiveActions.ActionKind.GESTURE, "screen-a", "gesture"))

        gate.grant("May I long-press this item?", "yes", "screen-a", "gesture")
        assertFalse(gate.hasPending())
    }

    @Test fun missingOrAmbiguousTargetDoesNotGrantSensitiveApproval() {
        val gate = ActionConfirmation { 1_000L }
        gate.grant("May I delete this item for Alex?", "yes", "screen-a", null)
        assertFalse(gate.hasPending())
        gate.grant("May I delete this item for Alex?", "yes", "screen-a", "")
        assertFalse(gate.hasPending())
    }

    @Test fun genericQuestionOrUnclearAnswerDoesNotGrantConsent() {
        val gate = ActionConfirmation { 1_000L }
        gate.grant("Are you sure?", "yes", "screen-a", "delete-button-a")
        assertFalse(gate.hasPending())
        gate.grant("May I delete this?", "maybe", "screen-a", "delete-button-a")
        assertFalse(gate.hasPending())
        gate.grant("May I not delete this?", "yes", "screen-a", "delete-button-a")
        assertFalse(gate.hasPending())
    }
}
