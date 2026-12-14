package com.jarvis.assistant.agent

import com.jarvis.assistant.ModelProfile
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OpenAiAuthenticationTest {
    @Test fun http401IsClassifiedAsInvalidCredentials() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":"invalid api key"}"""))
            val client = OkHttpClient.Builder().addInterceptor { chain ->
                val request = chain.request()
                chain.proceed(request.newBuilder().url(server.url(request.url.encodedPath)).build())
            }.build()
            val config = ModelProfile(
                name = "Custom", providerId = "custom", baseUrl = "https://api.example.com/v1",
                apiKey = "invalid-test-key", model = "test-model",
            ).toConfig().copy(runtimeClient = client)
            val session = OpenAiCompatibleSession(config, "test", emptyList())
            try {
                session.send("hello", emptyList())
                fail("Expected HTTP 401 to become ProviderAuthenticationException")
            } catch (error: ProviderAuthenticationException) {
                assertTrue(error.message.orEmpty().contains("HTTP 401"))
            }
        }
    }
}
