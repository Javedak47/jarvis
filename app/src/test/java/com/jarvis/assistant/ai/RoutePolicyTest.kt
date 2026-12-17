package com.jarvis.assistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutePolicyTest {
    private val local = Candidate("qwen", true)
    private val cloudA = Candidate("groq", false)
    private val cloudB = Candidate("gemini", false)
    private val all = listOf(cloudA, local, cloudB)

    private fun ids(l: List<Candidate>) = l.map { it.id }

    @Test fun offlineModeUsesOnlyLocal() {
        assertEquals(listOf("qwen"), ids(RoutePolicy.order(all, AiMode.OFFLINE, true, TaskKind.CHAT, "hi")))
        assertEquals(emptyList<String>(), ids(RoutePolicy.order(listOf(cloudA), AiMode.OFFLINE, true, TaskKind.CHAT, "hi")))
    }

    @Test fun onlineModePrefersCloudWhenReachable() {
        assertEquals(listOf("groq", "gemini", "qwen"), ids(RoutePolicy.order(all, AiMode.ONLINE, true, TaskKind.CHAT, "hi")))
        assertEquals(listOf("qwen"), ids(RoutePolicy.order(all, AiMode.ONLINE, false, TaskKind.CHAT, "hi")))
        assertEquals(emptyList<String>(), ids(RoutePolicy.order(listOf(cloudA), AiMode.ONLINE, false, TaskKind.CHAT, "hi")))
    }

    @Test fun savedOpenRouterProfileRemainsEligibleOnUnvalidatedInternetCapability() {
        val openRouter = com.jarvis.assistant.ModelProfile(
            name = "OpenRouter", providerId = "openrouter", baseUrl = "https://openrouter.ai/api/v1",
            apiKey = "test-key", model = "openrouter/free",
        )
        val selected = selectSavedProfiles(listOf(openRouter), AiMode.ONLINE, online = true, fallbackEnabled = true)
        assertEquals(listOf(openRouter), selected)
        assertEquals(listOf(openRouter.id), ids(RoutePolicy.order(
            selected.map { Candidate(it.id, Endpoints.isLocal(it.baseUrl)) },
            AiMode.ONLINE, online = true, TaskKind.CHAT, "hello",
        )))
    }

    @Test fun savedCloudProfilesRemainEligibleInAutoWhenInternetCapabilityExists() {
        val openRouter = com.jarvis.assistant.ModelProfile(
            name = "OpenRouter", providerId = "openrouter", baseUrl = "https://openrouter.ai/api/v1",
            apiKey = "test-key", model = "openrouter/free",
        )
        assertEquals(listOf(openRouter), selectSavedProfiles(listOf(openRouter), AiMode.AUTO, online = true, fallbackEnabled = true))
        assertEquals(emptyList<com.jarvis.assistant.ModelProfile>(), selectSavedProfiles(listOf(openRouter), AiMode.OFFLINE, online = true, fallbackEnabled = true))
    }

    @Test fun missingCloudCredentialsAreExcludedBeforeAutoSelection() {
        val geminiWithoutKey = com.jarvis.assistant.ModelProfile(
            name = "Gemini", providerId = "gemini",
            baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
            apiKey = "", model = "auto",
        )
        val localProfile = com.jarvis.assistant.ModelProfile(
            name = "Local", providerId = "custom", baseUrl = "http://127.0.0.1:8080/v1",
            apiKey = "", model = "qwen",
        )
        assertEquals(listOf(localProfile), selectSavedProfiles(
            listOf(geminiWithoutKey, localProfile), AiMode.AUTO, online = true, fallbackEnabled = true,
        ))
        assertEquals(emptyList<com.jarvis.assistant.ModelProfile>(), selectSavedProfiles(
            listOf(geminiWithoutKey), AiMode.AUTO, online = true, fallbackEnabled = true,
        ))
    }

    @Test fun autoWithoutInternetFallsBackToLocalOnly() {
        assertEquals(listOf("qwen"), ids(RoutePolicy.order(all, AiMode.AUTO, false, TaskKind.CHAT, "explain gravity")))
        assertEquals(emptyList<String>(), ids(RoutePolicy.order(listOf(cloudA), AiMode.AUTO, false, TaskKind.CHAT, "hi")))
        assertEquals(emptyList<String>(), ids(RoutePolicy.order(emptyList(), AiMode.AUTO, false, TaskKind.CHAT, "hi")))
    }

    @Test fun autoKeepsPhoneLocalBrainFirstForPhoneAutomationAndUsesCloudAsFallback() {
        assertEquals(listOf("qwen", "groq", "gemini"), ids(RoutePolicy.order(all, AiMode.AUTO, true, TaskKind.AGENT, "send a message")))
    }

    @Test fun autoPrefersLocalForSimpleEnglishChatAndKeepsCloudFallback() {
        assertEquals(listOf("qwen", "groq", "gemini"), ids(RoutePolicy.order(all, AiMode.AUTO, true, TaskKind.CHAT, "what is two plus two")))
    }

    @Test fun autoUsesPhoneLocalModelBeforeCloudForPhoneAutomation() {
        assertEquals(listOf("qwen", "groq", "gemini"), ids(RoutePolicy.order(all, AiMode.AUTO, true, TaskKind.AGENT, "open settings")))
    }

    @Test fun autoRoutesComplexMultiStepPhoneControlToCloudAndOfflineStaysLocal() {
        val complexTask = "Open WhatsApp, find my latest chat, send a message, then open YouTube"
        assertEquals("qwen", ids(RoutePolicy.order(all, AiMode.AUTO, true, TaskKind.AGENT, complexTask))[0])
        assertEquals(listOf("qwen"), ids(RoutePolicy.order(all, AiMode.AUTO, false, TaskKind.AGENT, complexTask)))
        assertEquals(listOf("qwen"), ids(RoutePolicy.order(all, AiMode.OFFLINE, true, TaskKind.AGENT, complexTask)))
    }


    @Test fun autoUsesCloudWhenNoLocalModelIsConfigured() {
        assertEquals(listOf("groq", "gemini"), ids(RoutePolicy.order(listOf(cloudA, cloudB), AiMode.AUTO, true, TaskKind.CHAT, "hello")))
    }

    @Test fun autoAlwaysStartsHindiEnglishAndHinglishChatOnDevice() {
        listOf(
            "explain how photosynthesis works",
            "what is the weather today",
            "मुझे एक कहानी सुनाओ",
            "mujhe batao ye kya hai",
            "one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen",
            "how are you",
        ).forEach { assertTrue(RoutePolicy.preferLocalForChat(it)) }
        assertTrue(RoutePolicy.mayNeedCloudEscalation("explain how photosynthesis works"))
        assertTrue(RoutePolicy.mayNeedCloudEscalation("what is the weather today"))
        assertTrue(RoutePolicy.mayNeedCloudEscalation("मुझे एक कहानी लिखकर समझाओ"))
        assertFalse(RoutePolicy.mayNeedCloudEscalation("Aap kaise hain"))
        assertEquals("qwen", ids(RoutePolicy.order(all, AiMode.AUTO, true, TaskKind.CHAT, "मुझे एक कहानी सुनाओ"))[0])
        assertEquals("qwen", ids(RoutePolicy.order(all, AiMode.AUTO, true, TaskKind.CHAT, "mujhe batao ye kya hai"))[0])
    }

    @Test fun trippedProvidersAreDemotedNotDropped() {
        var now = 0L
        val breaker = CircuitBreaker({ now })
        breaker.failure("groq")
        assertEquals(listOf("gemini", "qwen", "groq").sorted(), ids(RoutePolicy.order(all, AiMode.ONLINE, true, TaskKind.CHAT, "x", breaker)).sorted())
        assertEquals("groq", ids(RoutePolicy.order(all, AiMode.ONLINE, true, TaskKind.CHAT, "x", breaker)).last())
        breaker.failure("gemini"); breaker.failure("qwen")
        assertEquals(3, RoutePolicy.order(all, AiMode.ONLINE, true, TaskKind.CHAT, "x", breaker).size)
    }

    @Test fun breakerBacksOffAndRecovers() {
        var now = 0L
        val b = CircuitBreaker({ now }, baseMs = 1000, maxMs = 4000)
        assertFalse(b.isOpen("a"))
        b.failure("a")
        assertTrue(b.isOpen("a"))
        now = 1001
        assertFalse(b.isOpen("a"))
        b.failure("a")
        now += 1500
        assertTrue(b.isOpen("a"))
        now += 600
        assertFalse(b.isOpen("a"))
        b.failure("a"); b.failure("a"); b.failure("a")
        now += 4001
        assertFalse(b.isOpen("a"))
        b.failure("a")
        b.success("a")
        assertFalse(b.isOpen("a"))
    }

    @Test fun authenticationFailureUsesFifteenMinuteCooldownAndRecovers() {
        var now = 0L
        val breaker = CircuitBreaker({ now })
        breaker.authenticationFailure("anthropic")
        assertTrue(breaker.isOpen("anthropic"))
        now = CircuitBreaker.AUTH_FAILURE_COOLDOWN_MS - 1
        assertTrue(breaker.isOpen("anthropic"))
        now += 1
        assertFalse(breaker.isOpen("anthropic"))
        breaker.authenticationFailure("anthropic")
        breaker.success("anthropic")
        assertFalse(breaker.isOpen("anthropic"))
    }

    @Test fun startThrottleStopsRestartStorms() {
        var now = 0L
        val t = StartThrottle({ now }, cooldownMs = 1000, maxStarts = 2, windowMs = 10_000)
        assertTrue(t.tryAcquire())
        assertFalse(t.tryAcquire())
        now = 1500
        assertTrue(t.tryAcquire())
        now = 3000
        assertFalse(t.tryAcquire())
        now = 12_000
        assertTrue(t.tryAcquire())
    }

    @Test fun endpointClassification() {
        assertTrue(Endpoints.isLoopback("http://localhost:8080/v1"))
        assertTrue(Endpoints.isLoopback("http://127.0.0.1:8080/v1"))
        assertTrue(Endpoints.isLoopback("localhost:8080/v1"))
        assertFalse(Endpoints.isLoopback("https://api.groq.com/openai/v1"))
        assertTrue(Endpoints.isLocal("http://192.168.1.5:1234/v1"))
        assertFalse(Endpoints.isLoopback("http://192.168.1.5:1234/v1"))
        assertFalse(Endpoints.isLocal("https://openrouter.ai/api/v1"))
        assertEquals("http://127.0.0.1:8080", Endpoints.origin("http://127.0.0.1:8080/v1"))
        assertEquals("http://localhost:8080", Endpoints.origin("localhost:8080/v1"))
    }

    @Test fun modeParsing() {
        assertEquals(AiMode.OFFLINE, AiMode.parse("offline"))
        assertEquals(AiMode.AUTO, AiMode.parse(null))
        assertEquals(AiMode.AUTO, AiMode.parse("nonsense"))
    }
}
