package com.jarvis.assistant

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsSafePreferencesTest {
    @Test fun backupModelsAreOptInByDefaultAndExplicitChoicePersists() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("fallback-default-test", Context.MODE_PRIVATE)
        prefs.edit().clear().putBoolean("ultron_voice_migrated", true).putBoolean("screenshots_privacy_migrated", true).apply()

        val settings = Settings(context, "fallback-default-test")
        assertEquals(false, settings.fallbackEnabled)
        settings.fallbackEnabled = true
        assertEquals(true, Settings(context, "fallback-default-test").fallbackEnabled)
    }

    @Test fun wrongTypedStringPreferencesUseSafeDefaults() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("safe-pref-test", Context.MODE_PRIVATE)
        prefs.edit().clear()
            .putBoolean("ultron_voice_migrated", true)
            .putBoolean("screenshots_privacy_migrated", true)
            .putInt("voice_engine", 7)
            .putInt("notes", 9)
            .putInt("app_tips", 3)
            .apply()

        val settings = Settings(context, "safe-pref-test")
        assertEquals("system", settings.voiceEngine)
        assertEquals("", settings.personalNotes)
        assertEquals("", settings.appTips)
    }

    @Test fun missingStringPreferencesUseSafeDefaults() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("safe-pref-missing-test", Context.MODE_PRIVATE)
        prefs.edit().clear()
            .putBoolean("ultron_voice_migrated", true)
            .putBoolean("screenshots_privacy_migrated", true)
            .apply()

        val settings = Settings(context, "safe-pref-missing-test")
        assertEquals("system", settings.voiceEngine)
        assertEquals("", settings.personalNotes)
        assertEquals("", settings.appTips)
    }
}
