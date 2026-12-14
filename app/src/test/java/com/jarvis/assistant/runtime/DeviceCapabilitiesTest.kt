package com.jarvis.assistant.runtime

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.jarvis.assistant.ModelProfile
import com.jarvis.assistant.SecretStore
import com.jarvis.assistant.Settings
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.crypto.KeyGenerator

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DeviceCapabilitiesTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var settings: Settings

    @Before
    fun setUp() {
        context.getSharedPreferences("jarvis", Context.MODE_PRIVATE).edit().clear().commit()
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        SecretStore.setTestKey(key)
        settings = Settings(context)
    }

    @Test
    fun freshInstallReportsChatAndOptionalCapabilitiesUnavailable() {
        val result = DeviceCapabilities.detect(context, settings, EmbeddedRuntime.get(context))

        assertFalse(result.chatConfigured)
        assertFalse(result.speechRecognitionAvailable)
        assertFalse(result.wakeWordAvailable)
        assertFalse(result.phoneControlActive)
        assertFalse(result.localModelReady)
    }

    @Test
    fun validConfiguredCloudProfileEnablesChatWithoutAccessibilityOrMicrophone() {
        settings.saveProfile(
            ModelProfile(
                name = "Test Claude",
                providerId = "anthropic",
                baseUrl = "https://api.anthropic.com",
                apiKey = "test-key",
                model = "claude-test",
            ),
        )

        val result = DeviceCapabilities.detect(context, settings, EmbeddedRuntime.get(context))

        assertTrue(result.chatConfigured)
        assertFalse(result.speechRecognitionAvailable)
        assertFalse(result.wakeWordAvailable)
        assertFalse(result.phoneControlActive)
    }

    @Test
    fun insecureRemoteEndpointDoesNotReportChatReady() {
        settings.saveProfile(
            ModelProfile(
                name = "Insecure Custom",
                providerId = "custom",
                baseUrl = "http://example.com/v1",
                apiKey = "test-key",
                model = "test-model",
            ),
        )

        val result = DeviceCapabilities.detect(context, settings, EmbeddedRuntime.get(context))

        assertFalse(result.chatConfigured)
    }

    @Test
    fun cloudProfileWithoutRequiredKeyDoesNotReportChatReady() {
        settings.saveProfile(
            ModelProfile(
                name = "Incomplete Claude",
                providerId = "anthropic",
                baseUrl = "https://api.anthropic.com",
                apiKey = "",
                model = "claude-test",
            ),
        )

        val result = DeviceCapabilities.detect(context, settings, EmbeddedRuntime.get(context))

        assertFalse(result.chatConfigured)
    }
}
