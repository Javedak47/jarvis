package com.jarvis.assistant

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class PhoneInternetSearchSettingsInstrumentedTest {
    @Test
    fun directPhoneInternetSearchRequiresExplicitOptInAndPersistsChoice() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferenceName = "jarvis_phone_internet_${UUID.randomUUID()}"
        val prefs = context.getSharedPreferences(preferenceName, Context.MODE_PRIVATE)
        try {
            val settings = Settings(context, preferenceName)
            assertFalse("Direct web retrieval must be off on a fresh install", settings.phoneInternetSearchEnabled)

            settings.phoneInternetSearchEnabled = true
            assertTrue(Settings(context, preferenceName).phoneInternetSearchEnabled)

            settings.phoneInternetSearchEnabled = false
            assertFalse(Settings(context, preferenceName).phoneInternetSearchEnabled)
        } finally {
            prefs.edit().clear().commit()
            context.deleteSharedPreferences(preferenceName)
        }
    }
}
