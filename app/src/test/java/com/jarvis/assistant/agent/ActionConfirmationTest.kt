package com.jarvis.assistant.agent

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionConfirmationTest {\n    @Test fun approvalExpiresAfterThirtySecondsAndCannotBeReused() {\n        var now = 1_000L\n        val gate = ActionConfirmation { now }\n        gate.grant("May I send this message to Alex?", "yes", "screen-a", "send-button-a")\n        now += ActionConfirmation.MAX_AGE_MILLIS + 1\n        assertFalse(gate.consume(SensitiveActions.ActionKind.SEND, "screen-a", "send-button-a"))\n        assertFalse(gate.hasPending())\n        assertFalse(gate.consume(SensitiveActions.ActionKind.SEND, "screen-a", "send-button-a"))\n    }\n\n    @Test fun approvalCanBeUsedAtExpiryBoundary() {\n        var now = 1_000L\n        val gate = ActionConfirmation { now }\n        gate.grant("May I send this message to Alex?", "yes", "screen-a", "send-button-a")\n        now += ActionConfirmation.MAX_AGE_MILLIS\n        assertTrue(gate.consume(SensitiveActions.ActionKind.SEND, "screen-a", "send-button-a"))\n    }\n\n    @Test fun approvalRejectsClockMovingBackwards() {\n        var now = 2_000L\n        val gate = ActionConfirmation { now }\n        gate.grant("May I send this message to Alex?", "yes", "screen-a", "send-button-a")\n        now = 1_999L\n        assertFalse(gate.consume(SensitiveActions.ActionKind.SEND, "screen-a", "send-button-a"))\n    }
    @Test fun approvalIsOneShotAndBoundToActionAndScreen() {
        val gate = ActionConfirmation()
        gate.grant("May I send this message to Alex?", "yes", "screen-a", "send-button-a")
        assertTrue(gate.consume(SensitiveActions.ActionKind.SEND, "screen-a", "send-button-a"))
        assertFalse(gate.consume(SensitiveActions.ActionKind.SEND, "screen-a", "send-button-a"))
    }

    @Test fun mismatchedActionOrChangedScreenConsumesApproval() {
        val wrongAction = ActionConfirmation()
        wrongAction.grant("May I send this message?", "yes", "screen-a", "send-button-a")
        assertFalse(wrongAction.consume(SensitiveActions.ActionKind.DELETE, "screen-a", "delete-button-a"))
        assertFalse(wrongAction.consume(SensitiveActions.ActionKind.SEND, "screen-a", "send-button-a"))

        val changedScreen = ActionConfirmation()
        changedScreen.grant("May I call Alex?", "yes", "screen-a", "call-button-a")
        assertFalse(changedScreen.consume(SensitiveActions.ActionKind.CALL, "screen-b", "call-button-a"))
        assertFalse(changedScreen.consume(SensitiveActions.ActionKind.CALL, "screen-a", "call-button-a"))
    }

    @Test fun approvalCannotBeUsedOnAnotherControlOnTheSameScreen() {
        val gate = ActionConfirmation()
        gate.grant("May I send this message to Alex?", "yes", "screen-a", "send-button-a")
        assertFalse(gate.consume(SensitiveActions.ActionKind.SEND, "screen-a", "send-button-b"))
        assertFalse(gate.consume(SensitiveActions.ActionKind.SEND, "screen-a", "send-button-a"))
    }

    @Test fun invalidationClearsApprovalAtTaskBoundary() {
        val gate = ActionConfirmation()
        gate.grant("May I send this message to Alex?", "yes", "screen-a", "send-button-a")
        assertTrue(gate.hasPending())
        gate.invalidate()
        assertFalse(gate.consume(SensitiveActions.ActionKind.SEND, "screen-a", "send-button-a"))
    }

    @Test fun genericGestureApprovalIsRejectedUntilItCanBeBoundToExactAction() {
        val gate = ActionConfirmation()
        gate.grant("May I perform a swipe gesture?", "yes", "screen-a", "gesture")
        assertFalse(gate.hasPending())
        assertFalse(gate.consume(SensitiveActions.ActionKind.GESTURE, "screen-a", "gesture"))

        gate.grant("May I long-press this item?", "yes", "screen-a", "gesture")
        assertFalse(gate.hasPending())
    }

    @Test fun missingOrAmbiguousTargetDoesNotGrantSensitiveApproval() {
        val gate = ActionConfirmation()
        gate.grant("May I send this message to Alex?", "yes", "screen-a", null)
        assertFalse(gate.hasPending())
        gate.grant("May I send this message to Alex?", "yes", "screen-a", "")
        assertFalse(gate.hasPending())
    }

    @Test fun genericQuestionOrUnclearAnswerDoesNotGrantConsent() {
        val gate = ActionConfirmation()
        gate.grant("Are you sure?", "yes", "screen-a", "send-button-a")
        assertFalse(gate.hasPending())
        gate.grant("May I delete this?", "maybe", "screen-a", "delete-button-a")
        assertFalse(gate.hasPending())
        gate.grant("May I not delete this?", "yes", "screen-a", "delete-button-a")
        assertFalse(gate.hasPending())
    }
}
