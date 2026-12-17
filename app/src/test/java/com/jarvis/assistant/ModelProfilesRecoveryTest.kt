package com.jarvis.assistant

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ModelProfilesRecoveryTest {
    @Test fun skipsInvalidEntryAndBacksUpRawJson() {
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("models-recovery-test", Context.MODE_PRIVATE).edit().clear().apply()
        val valid = JSONObject().put("id", "valid-1").put("name", "Local").put("provider", "custom")
            .put("base", "http://localhost:8080/v1").put("key", "").put("model", "local-model")
        val raw = JSONArray().put(valid).put(JSONObject().put("name", "missing-id")).toString()
        context.getSharedPreferences("models-recovery-test", Context.MODE_PRIVATE).edit().putString("profiles", raw).apply()
        val profiles = Settings(context, "models-recovery-test").profiles()
        assertEquals(listOf("valid-1"), profiles.map { it.id })
        assertEquals(raw, context.getSharedPreferences("models-recovery-test", Context.MODE_PRIVATE)
            .getString("profiles_corrupt_backup", null))
    }

    @Test fun malformedRootJsonIsBackedUpAndReturnsEmptyList() {
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("models-recovery-root-test", Context.MODE_PRIVATE).edit().clear().apply()
        val raw = "[{not valid json"
        context.getSharedPreferences("models-recovery-root-test", Context.MODE_PRIVATE).edit().putString("profiles", raw).apply()
        val profiles = Settings(context, "models-recovery-root-test").profiles()
        assertTrue(profiles.isEmpty())
        assertEquals(raw, context.getSharedPreferences("models-recovery-root-test", Context.MODE_PRIVATE)
            .getString("profiles_corrupt_backup", null))
    }
}
