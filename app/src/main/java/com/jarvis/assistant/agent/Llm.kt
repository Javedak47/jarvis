package com.jarvis.assistant.agent

import com.jarvis.assistant.ApiKind
import com.jarvis.assistant.ai.Endpoints
import com.jarvis.assistant.ProviderConfig
import org.json.JSONObject

/** A tool the model can call, described with a JSON schema. Provider-neutral. */
data class ToolSpec(val name: String, val description: String, val parameters: JSONObject)

data class ToolCall(val id: String, val name: String, val arguments: JSONObject)

/** What the agent sends back after running a tool. */
data class ToolOutput(
    val callId: String,
    val text: String,
    val isError: Boolean = false,
    /** Optional JPEG screenshot to show the model. */
    val imageJpeg: ByteArray? = null,
)

data class AssistantTurn(
    val text: String,
    val toolCalls: List<ToolCall>,
    /** Set when the provider stopped for a reason the agent should surface (e.g. a refusal). */
    val stopNote: String? = null,
)

/**
 * One agent conversation. Each implementation keeps its history in the provider's native
 * format, which matters for providers (like Claude) whose responses must be replayed verbatim.
 */
class ProviderAuthenticationException(provider: String, message: String, statusCode: Int = 401) :
    java.io.IOException("$provider rejected the API key (HTTP $statusCode): $message")

/** The provider refused because of its request limits; the message says so in words the user can act on. */
class RateLimited(message: String) : java.io.IOException(message)

interface ChatSession {
    /** Progress worth showing while a request waits (a rate limit, a switch to another model). */
    fun onStatus(listener: (String) -> Unit) {}

    /** Cancel an in-flight request when supported by the provider. */
    fun cancel() {}

    /** Seed earlier plain-text conversation exchanges before the first request. */
    fun seedHistory(exchanges: List<Pair<String, String>>) {}

    /** Send the initial user message, or tool outputs for the previous turn's tool calls. */
    fun send(userText: String?, toolOutputs: List<ToolOutput>): AssistantTurn

    /** The actual model ID used for the most recent request, when the provider exposes it. */
    fun resolvedModelId(): String? = null

    /**
     * Like [send], but also reports the reply text piece by piece as it arrives, for providers that can stream it. Others
     * report the whole reply once at the end, so callers need no special case.
     */
    fun send(userText: String?, toolOutputs: List<ToolOutput>, onText: (String) -> Unit): AssistantTurn =
        send(userText, toolOutputs).also { if (it.text.isNotBlank()) onText(it.text) }
}

object Llm {
    /** Sends a tiny request to check the address, key and model. Returns the reply text; throws on failure. */
    fun test(config: ProviderConfig): String {
        // Verify transport, credentials, model availability and a basic text response.
        // Tool calling is a separate capability and must not make a healthy chat endpoint fail.
        val session = newSession(config, "You are being tested. Reply with the single word OK.", emptyList())
        val turn = session.send("Say OK.", emptyList())
        val reply = when {
            turn.text.isNotBlank() -> turn.text
            else -> throw java.io.IOException("The model returned an empty response.")
        }
        val model = session.resolvedModelId()
        return if (model.isNullOrBlank()) reply else "$reply · model: $model"
    }

    fun newSession(config: ProviderConfig, system: String, tools: List<ToolSpec>): ChatSession {
        require(config.runtimeClient != null || Endpoints.secure(config.baseUrl) || Endpoints.isLoopback(config.baseUrl)) { "Use HTTPS for remote models; plain HTTP is allowed only for a server running on this phone." }
        return when (config.preset.kind) {
            ApiKind.ANTHROPIC -> AnthropicSession(config, system, tools)
            ApiKind.OPENAI_COMPATIBLE -> OpenAiCompatibleSession(config, system, tools)
        }
    }
}
