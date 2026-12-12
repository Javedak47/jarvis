package com.jarvis.assistant.agent

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionConfirmationTest {
    @Test fun approvalIsOneShotAndBoundToActionAndScreen() {
        val gate = ActionConfirmation()
        gate.grant("May I send this message to Alex?", "yes", "screen-a")
        assertTrue(gate.consume(SensitiveActions.ActionKind.SEND, "screen-a"))
        assertFalse(gate.consume(SensitiveActions.ActionKind.SEND, "screen-a"))
    }

    @Test fun mismatchedActionOrChangedScreenConsumesApproval() {
        val wrongAction = ActionConfirmation()
        wrongAction.grant("May I send this message?", "yes", "screen-a")
        assertFalse(wrongAction.consume(SensitiveActions.ActionKind.DELETE, "screen-a"))
        assertFalse(wrongAction.consume(SensitiveActions.ActionKind.SEND, "screen-a"))

        val changedScreen = ActionConfirmation()
        changedScreen.grant("May I call Alex?", "yes", "screen-a")
        assertFalse(changedScreen.consume(SensitiveActions.ActionKind.CALL, "screen-b"))
        assertFalse(changedScreen.consume(SensitiveActions.ActionKind.CALL, "screen-a"))
    }

    @Test fun invalidationClearsApprovalAtTaskBoundary() {
        val gate = ActionConfirmation()
        gate.grant("May I send this message to Alex?", "yes", "screen-a")
        assertTrue(gate.hasPending())
        gate.invalidate()
        assertFalse(gate.consume(SensitiveActions.ActionKind.SEND, "screen-a"))
    }

    @Test fun genericQuestionOrUnclearAnswerDoesNotGrantConsent() {
        val gate = ActionConfirmation()
        gate.grant("Are you sure?", "yes", "screen-a")
        assertFalse(gate.hasPending())
        gate.grant("May I delete this?", "maybe", "screen-a")
        assertFalse(gate.hasPending())
        gate.grant("May I not delete this?", "yes", "screen-a")
        assertFalse(gate.hasPending())
    }
}
