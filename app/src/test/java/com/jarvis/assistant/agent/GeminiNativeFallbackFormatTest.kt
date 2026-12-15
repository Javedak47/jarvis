package com.jarvis.assistant.agent

import com.jarvis.assistant.PROVIDERS
import com.jarvis.assistant.ProviderConfig
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GeminiNativeFallbackFormatTest {
    private val session by lazy {
        OpenAiCompatibleSession(
            ProviderConfig(PROVIDERS.first { it.id == "gemini" }, "https://generativelanguage.googleapis.com/v1beta/openai", "AQ.test-key", "gemini-2.0-flash", ""),
            "system prompt",
            emptyList(),
        )
    }

    @Test fun nativeRequestPreservesToolCallAndResponseCycle() {
        val call = JSONObject().put("id", "call-1").put("type", "function").put("function",
            JSONObject().put("name", "open_app").put("arguments", JSONObject().put("package", "com.whatsapp").toString()))
        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", "Follow policy"))
            .put(JSONObject().put("role", "user").put("content", "Open WhatsApp"))
            .put(JSONObject().put("role", "assistant").put("content", "").put("tool_calls", JSONArray().put(call)))
            .put(JSONObject().put("role", "tool").put("tool_call_id", "call-1").put("content", "Opened"))
        val tools = JSONArray().put(JSONObject().put("type", "function").put("function",
            JSONObject().put("name", "open_app").put("description", "Open an app")
                .put("parameters", JSONObject().put("type", "object").put("properties",
                    JSONObject().put("package", JSONObject().put("type", "string"))))))
        val native = session.nativeGeminiRequestBody(JSONObject().put("messages", messages).put("tools", tools))
        assertEquals("Follow policy", native.getJSONObject("systemInstruction").getJSONArray("parts").getJSONObject(0).getString("text"))
        assertEquals("OBJECT", native.getJSONArray("tools").getJSONObject(0).getJSONArray("functionDeclarations")
            .getJSONObject(0).getJSONObject("parameters").getString("type"))
        val contents = native.getJSONArray("contents")
        assertTrue(contents.getJSONObject(1).getJSONArray("parts").getJSONObject(0).has("functionCall"))
        assertTrue(contents.getJSONObject(2).getJSONArray("parts").getJSONObject(0).has("functionResponse"))
    }

    @Test fun nativeFunctionCallResponseBecomesOpenAiToolCall() {
        val native = JSONObject().put("candidates", JSONArray().put(JSONObject()
            .put("finishReason", "STOP")
            .put("content", JSONObject().put("parts", JSONArray().put(
                JSONObject().put("functionCall", JSONObject().put("name", "open_app")
                    .put("args", JSONObject().put("package", "com.whatsapp")))
            )))))
        val openAi = session.nativeGeminiResponseToOpenAi(native)
        val choice = openAi.getJSONArray("choices").getJSONObject(0)
        val call = choice.getJSONObject("message").getJSONArray("tool_calls").getJSONObject(0)
        assertEquals("open_app", call.getJSONObject("function").getString("name"))
        assertEquals("com.whatsapp", JSONObject(call.getJSONObject("function").getString("arguments")).getString("package"))
        assertEquals("tool_calls", choice.getString("finish_reason"))
    }
}
