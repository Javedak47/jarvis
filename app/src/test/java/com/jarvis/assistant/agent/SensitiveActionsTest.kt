package com.jarvis.assistant.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SensitiveActionsTest {
    @Test fun ordinaryMessagesDoNotNeedExtraConfirmationButHighImpactActionsDo() {
        for (label in listOf("Send", "send message", "Reply", "WhatsApp: Send message", "Button: Send", "  Send  ", "संदेश भेजें", "भेजें", "जवाब")) {
            assertFalse(label, SensitiveActions.needsConfirmation(label))
            assertTrue(label, SensitiveActions.isOrdinarySendLabel(label))
        }
        for (label in listOf("Call", "Dial", "Post", "Pay now", "Place order", "Delete", "Send money", "Send password", "Button: Call", "Instagram: Share",
            "Continue", "Confirm", "Done", "Proceed", "Allow", "OK", "Button", "Subscribe", "Checkout", "Recharge",
            "Connect account", "Grant access", "कॉल करें", "भुगतान करें", "पैसे भेजें", "हटाएँ", "मिटाएं", "पोस्ट करें", "जारी रखें")) {
            assertTrue(label, SensitiveActions.needsConfirmation(label))
        }
    }

    @Test fun sensitivePayloadAndMoneyTransfersStillNeedConfirmation() {
        for (label in listOf("Send money", "Send password", "Send OTP", "Send bank details", "Send card details", "Send confidential data")) {
            assertTrue(label, SensitiveActions.needsConfirmation(label))
        }
    }

    @Test fun ordinaryNavigationAndReadOnlyControlsDoNotNeedConfirmation() {
        for (label in listOf("Search", "Back", "Home", "Menu", "Close", "Next page", "Previous page",
            "Messages", "Calls", "Sender name", "Type a message", "View your location settings",
            "Settings", "Profile", "Contacts", "Open")) {
            assertFalse(label, SensitiveActions.needsConfirmation(label))
        }
    }

    @Test fun unlabeledControlsFailClosed() {
        assertTrue(SensitiveActions.needsConfirmation(""))
        assertTrue(SensitiveActions.needsConfirmation("   "))
    }

    @Test fun questionMustNameTheActionAndMustNotBeNegative() {
        assertEquals(null, SensitiveActions.kindForQuestion("Can I send this ordinary message to Alex?"))
        assertEquals(SensitiveActions.ActionKind.PAYMENT, SensitiveActions.kindForQuestion("Confirm this payment?"))
        assertEquals(SensitiveActions.ActionKind.PAYMENT, SensitiveActions.kindForQuestion("May I subscribe to this plan?"))
        assertEquals(SensitiveActions.ActionKind.GESTURE, SensitiveActions.kindForQuestion("May I swipe this item?"))
        assertEquals(SensitiveActions.ActionKind.GESTURE, SensitiveActions.kindForQuestion("May I long-press this message to delete it?"))
        assertEquals(null, SensitiveActions.kindForQuestion("Are you sure?"))
        assertEquals(null, SensitiveActions.kindForQuestion("Should I not send this?"))
    }

    @Test fun recoveryCanMatchAnOrdinarySendControlWithoutChangingNormalPolicy() {
        assertFalse(SensitiveActions.needsConfirmation("Send"))
        assertTrue(SensitiveActions.labelMatchesActionKind(SensitiveActions.ActionKind.SEND, "Send"))
        assertTrue(SensitiveActions.labelMatchesActionKind(SensitiveActions.ActionKind.SEND, "Reply"))
        assertFalse(SensitiveActions.labelMatchesActionKind(SensitiveActions.ActionKind.SEND, "Search"))
        assertFalse(SensitiveActions.labelMatchesActionKind(SensitiveActions.ActionKind.CALL, "Send"))
        assertEquals(SensitiveActions.ActionKind.SEND,
            SensitiveActions.kindForConfirmation("Send", SensitiveActions.ActionKind.SEND))
        assertEquals(SensitiveActions.ActionKind.SEND,
            SensitiveActions.kindForConfirmation("Reply", SensitiveActions.ActionKind.SEND))
        assertEquals(null, SensitiveActions.kindForConfirmation("Send", null))
        assertEquals(SensitiveActions.ActionKind.PAYMENT,
            SensitiveActions.kindForConfirmation("Send money", SensitiveActions.ActionKind.PAYMENT))
        assertEquals(null, SensitiveActions.kindForConfirmation("Search", SensitiveActions.ActionKind.SEND))
    }

    @Test fun approvalMustMatchTheLiveActionKind() {
        assertTrue(SensitiveActions.confirmationMatches(SensitiveActions.ActionKind.SEND, SensitiveActions.ActionKind.SEND, true))
        assertFalse(SensitiveActions.confirmationMatches(SensitiveActions.ActionKind.DELETE, SensitiveActions.ActionKind.SEND, true))
        assertFalse(SensitiveActions.confirmationMatches(SensitiveActions.ActionKind.SEND, null, false))
        assertFalse(SensitiveActions.confirmationMatches(SensitiveActions.ActionKind.UNKNOWN, null, true))
        assertTrue(SensitiveActions.confirmationMatches(null, null, false))
    }

    @Test fun scrollFallbackNeverSynthesizesHorizontalGestures() {
        assertTrue(SensitiveActions.canFallbackScroll("up"))
        assertTrue(SensitiveActions.canFallbackScroll("down"))
        assertFalse(SensitiveActions.canFallbackScroll("left"))
        assertFalse(SensitiveActions.canFallbackScroll("right"))
    }

    @Test fun onlyAClearYesConfirms() {
        for (a in listOf("yes", "Yeah go ahead", "ok send it", "haan", "theek hai", "हाँ", "हां कर दो")) assertTrue(a, SensitiveActions.isYes(a))
        for (a in listOf(null, "", "no", "no don't send it", "yes no wait", "maybe", "nahi", "नहीं", "hmm let me think")) assertFalse(a.toString(), SensitiveActions.isYes(a))
    }

    @Test fun searchBoxesAreRecognisedAndEnterCannotSubmitNonSearchFields() {
        for (t in listOf("com.google.android.youtube:id/search_edit_text", "Search YouTube", "खोजें")) assertTrue(t, SensitiveActions.looksLikeSearch(t))
        for (t in listOf("com.whatsapp:id/entry", "Message", "Type a message")) assertFalse(t, SensitiveActions.looksLikeSearch(t))
        assertTrue(SensitiveActions.canPressEnter(true))
        assertFalse(SensitiveActions.canPressEnter(false))
    }

    @Test fun phoneControlPromptRequiresActionSpecificApprovalAndVisibleSendButton() {
        val prompt = PhoneAgent.staticPrompt(onPhone = false, confirmSensitive = true)
        assertTrue(prompt.contains("ask_user"))
        assertTrue(prompt.contains("ordinary message/email/reply"))
        assertTrue(prompt.contains("explicit spoken command authorizes"))
        assertTrue(prompt.contains("tap Send once"))
        assertTrue(prompt.contains("screen-bound"))
        val recoveryPrompt = PhoneAgent.staticPrompt(
            onPhone = false,
            confirmSensitive = true,
            requireFreshConfirmationForAllSideEffects = true,
        )
        assertTrue(recoveryPrompt.contains("previous side effect has an uncertain outcome"))
        assertTrue(recoveryPrompt.contains("ANY new Send/Reply, Call, Payment"))
        assertFalse(recoveryPrompt.contains("explicit spoken command authorizes"))
        assertFalse(PhoneAgent.staticPrompt(onPhone = true, confirmSensitive = false).contains("screen-bound"))
    }
}
