package com.jarvis.assistant.agent

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.jarvis.assistant.Settings
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
class PhoneAgentAccessibilityGateTest {

    private class RecordingHost : AgentHost {
        val statuses = mutableListOf<String>()
        override fun status(text: String) { statuses += text }
        override fun ask(question: String): String? = null
        override val isCancelled: Boolean = false
    }

    @Test
    fun phoneControlReturnsClearUnavailableResultWhenAccessibilityIsNotConnected() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settings = Settings(context, "phone-agent-accessibility-" + UUID.randomUUID())
        val host = RecordingHost()

        val result = PhoneAgent(settings, host).run("open Settings")

        assertFalse(result.success)
        assertTrue(
            "Expected an explicit Android Accessibility availability explanation, got: ${result.summary}",
            result.summary.contains("Phone control is unavailable", ignoreCase = true),
        )
        // The agent must stop before model setup, screen observation or any attempted UI action.
        assertTrue(host.statuses.isEmpty())
    }
    @Test
    fun webSearchToolIsOnlyExposedWhenInternetSearchIsEnabled() {
        val disabled = PhoneAgent.toolSpecs(onPhone = false, screenshots = false)
        val enabled = PhoneAgent.toolSpecs(onPhone = false, screenshots = false, webSearchEnabled = true)

        assertFalse(disabled.any { it.name == "web_search" })
        assertTrue(enabled.any { it.name == "web_search" })
    }

}
