package com.jarvis.assistant.agent

import com.jarvis.assistant.ModelProfile
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AnthropicTransportTest {

    @Test fun messagesClassifyHttp401AsInvalidCredentials() {
        MockWebServer().use { server ->
            server.start()
            // The Anthropic SDK may retry authentication failures; keep a response queued
            // for each attempt so the test observes the intended 401 instead of timing out.
            repeat(3) {
                server.enqueue(MockResponse().setResponseCode(401)
                    .setHeader("Content-Type", "application/json")
                    .setBody("""{"error":{"type":"authentication_error","message":"invalid x-api-key"}}"""))
            }
            val client = OkHttpClient.Builder().addInterceptor { chain ->
                val request = chain.request()
                chain.proceed(request.newBuilder().url(server.url(request.url.encodedPath)).build())
            }.build()
            val config = ModelProfile(
                name = "Claude", providerId = "anthropic", baseUrl = AnthropicTransport.ORIGIN,
                apiKey = "invalid-test-key", model = "claude-test",
            ).toConfig()
            val session = AnthropicSession(config, "Test", emptyList(), AnthropicTransport(config.apiKey, client))
            try {
                session.send("hello", emptyList())
                fail("Expected HTTP 401 to become ProviderAuthenticationException")
            } catch (error: ProviderAuthenticationException) {
                assertTrue(error.message.orEmpty().contains("HTTP 401"))
            }
        }
    }

    @Test fun messagesClassifyHttp403AsAuthenticationOrAccessDenied() {
        MockWebServer().use { server ->
            server.start()
            repeat(3) {
                server.enqueue(MockResponse().setResponseCode(403)
                    .setHeader("Content-Type", "application/json")
                    .setBody("""{"error":{"type":"permission_error","message":"model access denied"}}"""))
            }
            val client = OkHttpClient.Builder().addInterceptor { chain ->
                val request = chain.request()
                chain.proceed(request.newBuilder().url(server.url(request.url.encodedPath)).build())
            }.build()
            val config = ModelProfile(
                name = "Claude", providerId = "anthropic", baseUrl = AnthropicTransport.ORIGIN,
                apiKey = "test-key", model = "claude-test",
            ).toConfig()
            val session = AnthropicSession(config, "Test", emptyList(), AnthropicTransport(config.apiKey, client))
            try {
                session.send("hello", emptyList())
                fail("Expected HTTP 403 to become ProviderAuthenticationException")
            } catch (error: ProviderAuthenticationException) {
                assertTrue(error.message.orEmpty().contains("HTTP 403"))
            }
        }
    }

    @Test fun messagesUseOnlyTheFixedOriginAndCarryTheSdkBody() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setHeader("Content-Type", "application/json").setBody(
                """{"id":"msg_test","type":"message","role":"assistant","model":"m","content":[{"type":"text","text":"OK"}],"stop_reason":"end_turn","usage":{"input_tokens":3,"output_tokens":1}}"""))
            val client = OkHttpClient.Builder().addInterceptor { chain ->
                val req = chain.request()
                assertEquals("https://api.anthropic.com/v1/messages", req.url.toString())
                chain.proceed(req.newBuilder().url(server.url(req.url.encodedPath)).build())
            }.build()
            val cfg = ModelProfile(name = "Claude", providerId = "anthropic", baseUrl = AnthropicTransport.ORIGIN, apiKey = "dummy", model = "m", effort = "").toConfig()
            val session = AnthropicSession(cfg, "Test", emptyList(), AnthropicTransport(cfg.apiKey, client))
            assertEquals("OK", session.send("hello", emptyList()).text)
            val request = server.takeRequest()
            assertEquals("dummy", request.getHeader("x-api-key"))
            assertEquals("2023-06-01", request.getHeader("anthropic-version"))
            assertTrue(request.body.readUtf8().contains("hello"))
        }
    }

    @Test
    fun cancellingOneConcurrentRequestDoesNotCancelTheOther() {
        val client = OkHttpClient()
        val firstCall = client.newCall(Request.Builder().url("https://example.com/first").build())
        val secondCall = client.newCall(Request.Builder().url("https://example.com/second").build())
        val firstRequest = AnthropicRequestCall()
        val secondRequest = AnthropicRequestCall()
        firstRequest.attach(firstCall)
        secondRequest.attach(secondCall)

        firstRequest.cancel()

        assertTrue("the cancelled request's call should be cancelled", firstCall.isCanceled())
        assertFalse("a concurrent request must remain active", secondCall.isCanceled())
    }

}
