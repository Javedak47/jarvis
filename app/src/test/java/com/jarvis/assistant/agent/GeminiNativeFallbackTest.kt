package com.jarvis.assistant.agent

import com.jarvis.assistant.PROVIDERS
import com.jarvis.assistant.ProviderConfig
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GeminiNativeFallbackTest {
    @Test fun http400RetriesNativeGenerateContentWithGoogleHeaderOnly() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":{"message":"unsupported auth scheme"}}"""))
            server.enqueue(MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
                .setBody("""{"candidates":[{"content":{"parts":[{"text":"Native Gemini reply"}]},"finishReason":"STOP"}]}"""))
            val client = routingClient(server)
            val config = ProviderConfig(
                PROVIDERS.first { it.id == "gemini" },
                server.url("/v1beta/openai").toString().trimEnd('/'),
                "AQ.test-key", "gemini-2.0-flash", "", runtimeClient = client,
            )
            val turn = OpenAiCompatibleSession(config, "test system", emptyList()).send("hello", emptyList())
            assertEquals("Native Gemini reply", turn.text)
            val compatible = server.takeRequest()
            val native = server.takeRequest()
            assertEquals("/v1beta/openai/chat/completions", compatible.path)
            assertEquals("Bearer AQ.test-key", compatible.getHeader("Authorization"))
            assertNull(compatible.getHeader("x-goog-api-key"))
            assertEquals("/v1beta/models/gemini-2.0-flash:generateContent", native.path)
            assertEquals("AQ.test-key", native.getHeader("x-goog-api-key"))
            assertNull(native.getHeader("Authorization"))
        }
    }

    @Test fun http404RetriesNativeGenerateContentToo() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(404).setBody("""{"error":{"message":"OpenAI compatibility route unavailable"}}"""))
            server.enqueue(MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
                .setBody("""{"candidates":[{"content":{"parts":[{"text":"Native fallback after 404"}]},"finishReason":"STOP"}]}"""))
            val config = ProviderConfig(
                PROVIDERS.first { it.id == "gemini" },
                server.url("/v1beta/openai").toString().trimEnd('/'),
                "AQ.test-key", "gemini-2.0-flash", "", runtimeClient = routingClient(server),
            )
            val turn = OpenAiCompatibleSession(config, "test", emptyList()).send("hello", emptyList())
            assertEquals("Native fallback after 404", turn.text)
            assertEquals("/v1beta/openai/chat/completions", server.takeRequest().path)
            assertEquals("/v1beta/models/gemini-2.0-flash:generateContent", server.takeRequest().path)
        }
    }

    @Test fun http403DoesNotRetryOrLeakGoogleHeader() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(403).setBody("""{"error":{"message":"permission denied"}}"""))
            val config = ProviderConfig(
                PROVIDERS.first { it.id == "gemini" },
                server.url("/v1beta/openai").toString().trimEnd('/'),
                "AQ.test-key", "gemini-2.0-flash", "", runtimeClient = routingClient(server),
            )
            try {
                OpenAiCompatibleSession(config, "test", emptyList()).send("hello", emptyList())
                throw AssertionError("Expected authentication exception")
            } catch (error: ProviderAuthenticationException) {
                assertTrue(error.message.orEmpty().contains("HTTP 403"))
            }
            val request = server.takeRequest()
            assertEquals("Bearer AQ.test-key", request.getHeader("Authorization"))
            assertNull(request.getHeader("x-goog-api-key"))
            assertEquals(0, server.requestCount - 1)
        }
    }

    private fun routingClient(server: MockWebServer) = OkHttpClient.Builder().addInterceptor { chain ->
        val original = chain.request()
        val target = server.url(original.url.encodedPath).newBuilder()
            .encodedQuery(original.url.encodedQuery).build()
        chain.proceed(original.newBuilder().url(target).build())
    }.build()
}
