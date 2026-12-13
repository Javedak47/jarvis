package com.jarvis.assistant.agent

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs the destructive-action policy on Android's instrumentation runner as well as
 * the JVM/Robolectric suite. These tests do not click controls in other apps.
 */
@RunWith(AndroidJUnit4::class)
class SensitiveActionsInstrumentedTest {
    @Test
    fun sendCallPaymentDeleteAndPostLabelsAreClassifiedAsSensitive() {
        assertEquals(SensitiveActions.ActionKind.SEND, SensitiveActions.kindForLabel("Send"))
        assertEquals(SensitiveActions.ActionKind.CALL, SensitiveActions.kindForLabel("Call"))
        assertEquals(SensitiveActions.ActionKind.PAYMENT, SensitiveActions.kindForLabel("Pay now"))
        assertEquals(SensitiveActions.ActionKind.DELETE, SensitiveActions.kindForLabel("Delete"))
        assertEquals(SensitiveActions.ActionKind.POST, SensitiveActions.kindForLabel("Publish post"))
    }

    @Test
    fun navigationAndReadOnlyLabelsRemainUsableWithoutSensitiveConsent() {
        assertEquals(null, SensitiveActions.kindForLabel("Back"))
        assertEquals(null, SensitiveActions.kindForLabel("Search"))
        assertEquals(null, SensitiveActions.kindForLabel("Chats"))
        assertFalse(SensitiveActions.needsConfirmation("Open"))
    }

    @Test
    fun genericCommitControlsFailClosedAsUnknownSensitiveActions() {
        assertEquals(SensitiveActions.ActionKind.UNKNOWN, SensitiveActions.kindForLabel("Confirm"))
        assertTrue(SensitiveActions.needsConfirmation("Submit"))
        assertFalse(SensitiveActions.confirmationMatches(
            SensitiveActions.ActionKind.UNKNOWN,
            SensitiveActions.ActionKind.SEND,
            confirmed = true,
        ))
    }

    @Test
    fun horizontalGestureFallbackIsBlockedButVerticalScrollIsAllowed() {
        assertFalse(SensitiveActions.canFallbackScroll("left"))
        assertFalse(SensitiveActions.canFallbackScroll("right"))
        assertTrue(SensitiveActions.canFallbackScroll("up"))
        assertTrue(SensitiveActions.canFallbackScroll("down"))
    }

    @Test
    fun unclearOrNegativeAnswersNeverCountAsConsent() {
        assertFalse(SensitiveActions.isYes("maybe"))
        assertFalse(SensitiveActions.isYes("no"))
        assertFalse(SensitiveActions.isYes("not now"))
        assertTrue(SensitiveActions.isYes("yes"))
        assertTrue(SensitiveActions.isYes("haan"))
    }
}
