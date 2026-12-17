package com.jarvis.assistant.agent

import android.util.Base64
import android.util.Log
import android.os.SystemClock
import com.jarvis.assistant.ProviderConfig
import com.jarvis.assistant.ai.Endpoints
import com.jarvis.assistant.ai.GeminiModels
import com.jarvis.assistant.ai.Connectivity
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Protocol
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/** Normalize a compatible API base URL without duplicating version or completion path segments. */
internal fun normalizeChatCompletionsUrl(baseUrl: String): String {
    val trimmed = baseUrl.trim().trimEnd('/')
    val normalized = trimmed.replace(Regex("/v1(?:/v1)+(?=/|$)"), "/v1")
    return if (normalized.endsWith("/chat/completions")) normalized else "$normalized/chat/completions"
}

/** Redact credential-like fields and cap provider response text before writing it to Android logs. */
internal fun redactAndTruncateProviderErrorForLog(body: String, maxChars: Int = 300): String {
    val redacted = body
        .replace(Regex("""(?i)(bearer\s+)[A-Za-z0-9._~+/-]+=*"""), "$1[REDACTED]")
        .replace(
            Regex("""(?i)(["']?)(api[_-]?key|access[_-]?token|refresh[_-]?token|authorization|secret|password)(["']?\s*[:=]\s*["']?)([^"'\s,}]+)(["']?)"""),
            "$1$2$3[REDACTED]$5",
        )
        .replace(Regex("""(?i)(sk-[A-Za-z0-9_-]{8,}|gsk_[A-Za-z0-9]{8,}|AIza[A-Za-z0-9_-]{20,})"""), "[REDACTED]")
    return redacted.take(maxChars.coerceAtLeast(0))
}

/**
 * Any server that speaks the OpenAI Chat Completions API with tool calling:
 * OpenAI, LM Studio, Ollama, OpenRouter, Gemini, Groq, vLLM, llama.cpp server, ...
 */
class OpenAiCompatibleSession(
    private val config: ProviderConfig,
    system: String,
    toolSpecs: List<ToolSpec>,
) : ChatSession {

    /** A server on this phone: fail fast when it is down, give it time when it is busy reading a long prompt. */
    private val onPhone = Endpoints.isLoopback(config.baseUrl)
    /** The bundled llama.cpp runtime is identified by its dedicated client, not by loopback alone.
     * Other apps on this phone (for example OmniRoute) may also expose OpenAI-compatible APIs. */
    private val bundledRuntime = config.runtimeClient != null
    private val withTools = toolSpecs.isNotEmpty()

    // One shared client (connection pool and threads); only the timeouts differ per session.
    private val http = (config.runtimeClient ?: SHARED_CLIENT).newBuilder()
        .followRedirects(false)
        .connectTimeout(if (onPhone) 3 else 20, TimeUnit.SECONDS)
        .readTimeout(
            when {
                onPhone && withTools -> 240L // a phone-control prompt is long and the phone's model is slow
                onPhone -> 90L
                else -> 120L
            },
            TimeUnit.SECONDS,
        )
        .build()

    /** The model asked for. "auto" for Gemini becomes a real model on the first request (see [GeminiModels]). */
    private var model = config.model

    private val cancelled = AtomicBoolean(false)
    private val activeCall = AtomicReference<Call?>(null)

    override fun cancel() {
        cancelled.set(true)
        activeCall.getAndSet(null)?.cancel()
    }

    private val tools = toolsJson(toolSpecs)

    override fun resolvedModelId(): String? = model.takeUnless { GeminiModels.isAuto(it) }

    private val messages = mutableListOf(JSONObject().put("role", "system").put("content", system))

    override fun seedHistory(exchanges: List<Pair<String, String>>) {
        if (messages.size != 1) return
        exchanges.takeLast(6).forEach { (user, assistant) ->
            messages += JSONObject().put("role", "user").put("content", user)
            messages += JSONObject().put("role", "assistant").put("content", assistant)
        }
    }

    override fun send(userText: String?, toolOutputs: List<ToolOutput>): AssistantTurn {
        val images = mutableListOf<ByteArray>()
        for (out in toolOutputs) {
            messages += JSONObject().put("role", "tool").put("tool_call_id", out.callId)
                .put("content", if (out.isError) "ERROR: ${out.text}" else out.text)
            out.imageJpeg?.let { images += it }
        }
        if (userText != null || images.isNotEmpty()) {
            // Tool messages can't carry images, so screenshots go in a follow-up user message.
            val parts = JSONArray()
            parts.put(JSONObject().put("type", "text").put("text", userText ?: "Screenshot of the current screen:"))
            images.forEach { jpeg ->
                parts.put(
                    JSONObject().put("type", "image_url").put(
                        "image_url",
                        JSONObject().put("url", "data:image/jpeg;base64," + Base64.encodeToString(jpeg, Base64.NO_WRAP))
                    )
                )
            }
            messages += JSONObject().put("role", "user").put("content", if (images.isEmpty()) userText else parts)
        }

        val requestStartedAt = SystemClock.elapsedRealtime()
        val gemini = GeminiModels.isGemini(config)
        val json = try {
            val response = execute(stream = false)
            val headersAt = SystemClock.elapsedRealtime()
            response.use { resp ->
                val text = resp.body?.string().orEmpty()
                val bodyReadAt = SystemClock.elapsedRealtime()
                if (!resp.isSuccessful) {
                    Log.e("JarvisAPI", "HTTP ${resp.code} from ${config.preset.label}")
                    if (resp.code == 401 || resp.code == 403) throw ProviderAuthenticationException(config.preset.label, text.take(500), resp.code)
                    throw IOException(if (gemini) "HTTP ${resp.code} from ${config.preset.label}: ${text.take(500)}" else "HTTP ${resp.code} from ${config.preset.label}: ${text.take(500)}")
                }
                val parsed = JSONObject(text)
                val parsedAt = SystemClock.elapsedRealtime()
                Log.i(
                    "JarvisTiming",
                    "provider=${config.preset.label} model=$model " +
                        "headers=${headersAt - requestStartedAt}ms " +
                        "body=${bodyReadAt - headersAt}ms " +
                        "json=${parsedAt - bodyReadAt}ms " +
                        "total=${parsedAt - requestStartedAt}ms"
                )
                parsed
            }
        } finally {
            activeCall.set(null)
        }

        val choice = json.getJSONArray("choices").getJSONObject(0)
        val message = choice.getJSONObject("message")
        val calls = mutableListOf<ToolCall>()
        val rawCalls = message.optJSONArray("tool_calls")
        if (rawCalls != null) {
            for (i in 0 until rawCalls.length()) {
                val c = rawCalls.getJSONObject(i)
                // Some local servers omit ids; the follow-up tool message needs one either way.
                if (c.optString("id").isBlank()) c.put("id", "call_" + UUID.randomUUID().toString().take(8))
                val fn = c.getJSONObject("function")
                val args = when (val a = fn.opt("arguments")) {
                    is JSONObject -> a
                    is String -> runCatching { JSONObject(a.ifBlank { "{}" }) }.getOrElse { JSONObject() }
                    else -> JSONObject()
                }
                calls += ToolCall(c.getString("id"), fn.getString("name"), args)
            }
        }
        messages += JSONObject().put("role", "assistant")
            .put("content", message.optString("content", "").takeUnless { message.isNull("content") } ?: "")
            .apply { if (rawCalls != null && rawCalls.length() > 0) put("tool_calls", rawCalls) }

        val finish = choice.optString("finish_reason")
        val note = if (finish == "length") "Response was cut off (max tokens)." else null
        return AssistantTurn(message.optString("content", "").takeUnless { message.isNull("content") } ?: "", calls, note)
    }

    private fun buildBody(stream: Boolean): JSONObject = JSONObject()
        .put("model", model)
        .put("messages", JSONArray(trimmedHistory()))
        .apply {
            // Only Jarvis's bundled on-device model gets this small-model output cap.
            // A loopback OpenAI-compatible proxy (such as OmniRoute) may serve a much larger remote model.
            if (bundledRuntime) put("max_tokens", maxTokens())
            if (stream) put("stream", true)
            if (tools.length() > 0) {
                put("tools", tools)
                put("tool_choice", "auto")
            }
            if (bundledRuntime) {
                // llama.cpp-specific options belong only to Jarvis's bundled runtime.
                // Do not leak them to arbitrary loopback OpenAI-compatible servers such as OmniRoute.
                put("cache_prompt", true)
                put("temperature", 0.3)
            }
        }

    /** Plain chat streams: [onText] gets each piece as it arrives, so speech can start with the first sentence. */
    override fun send(userText: String?, toolOutputs: List<ToolOutput>, onText: (String) -> Unit): AssistantTurn {
        // A reply with tool calls is only usable whole, so anything involving tools is not streamed.
        if (GeminiModels.isGemini(config) || tools.length() > 0 || toolOutputs.isNotEmpty() || userText == null) return super.send(userText, toolOutputs, onText)
        messages += JSONObject().put("role", "user").put("content", userText)

        val startedAt = SystemClock.elapsedRealtime()
        var firstTokenAt = 0L
        val text = StringBuilder()
        try {
            execute(stream = true).use { resp ->
                if (!resp.isSuccessful) {
                    val err = resp.body?.string().orEmpty()
                    Log.e("JarvisAPI", "HTTP ${resp.code}: ${redactAndTruncateProviderErrorForLog(err)}")
                    if (resp.code == 401 || resp.code == 403) throw ProviderAuthenticationException(config.preset.label, err.take(500), resp.code)
                    throw IOException(if (GeminiModels.isGemini(config)) "HTTP ${resp.code} from ${config.preset.label}: ${err.take(500)}" else "HTTP ${resp.code} from ${config.preset.label}: ${err.take(500)}")
                }
                val reader = (resp.body ?: throw IOException("Empty response")).byteStream().bufferedReader()
                while (true) {
                    if (cancelled.get()) throw IOException("Cancelled")
                    val line = reader.readLine() ?: break
                    val event = SseParser.parseLine(line)
                    if (event is SseParser.Event.Done) break
                    if (event is SseParser.Event.Text) {
                        if (text.isEmpty()) firstTokenAt = SystemClock.elapsedRealtime()
                        text.append(event.text)
                        onText(event.text)
                    }
                }
            }
        } finally {
            activeCall.set(null)
        }
        val now = SystemClock.elapsedRealtime()
        Log.i("JarvisTiming", "stream provider=${config.preset.label} firstToken=${if (firstTokenAt > 0) firstTokenAt - startedAt else -1}ms total=${now - startedAt}ms chars=${text.length}")
        messages += JSONObject().put("role", "assistant").put("content", text.toString())
        return AssistantTurn(text.toString(), emptyList(), null)
    }

    /**
     * Sends the conversation and returns the response, still open. For Gemini, "auto" is resolved first, and a model that
     * no longer exists (HTTP 404) is swapped for a supported one and the request is sent once more.
     */
    private fun execute(stream: Boolean): okhttp3.Response {
        val gemini = GeminiModels.isGemini(config)
        if (gemini && GeminiModels.isAuto(model)) model = GeminiModels.resolve(http, config)
        // A model that hit its limit earlier (today's allowance, or this minute's) is skipped, not asked again.
        else if (gemini && (GeminiModels.isLimited(config, model) || GeminiModels.isUnavailable(config, model))) {
            val previous = model
            val next = runCatching { GeminiModels.alternative(http, config, previous) }.getOrNull()
                ?: throw RateLimited("No other usable free-tier model is available right now. Your available Gemini models may be rate-limited or inaccessible; check quota/model access and retry later.")
            model = next
        }
        var switches = 0
        var waits = 0
        var networkRetries = 0
        while (true) {
            val bodyText = buildBody(stream).toString()
            Log.i("JarvisTiming", "request provider=${config.preset.label} model=$model stream=$stream local=$onPhone promptChars=${bodyText.length}")
            val request = Request.Builder()
                .url(normalizeChatCompletionsUrl(config.baseUrl))
                .apply { if (config.apiKey.isNotBlank()) header("Authorization", "Bearer ${config.apiKey}") }
                .post(bodyText.toRequestBody("application/json".toMediaType()))
                .build()
            if (cancelled.get()) throw IOException("Cancelled")
            val call = http.newCall(request)
            activeCall.set(call)
            if (cancelled.get()) call.cancel()
            val response = try {
                call.execute()
            } catch (error: IOException) {
                activeCall.compareAndSet(call, null)
                val mayRetry = Connectivity.shouldRetryCloudCall(onPhone, cancelled.get(), config.networkAvailable?.invoke() == true, networkRetries)
                if (!mayRetry) throw error
                networkRetries++
                // Recheck the validated network immediately; never block the caller with a sleep.
                if (cancelled.get() || config.networkAvailable?.invoke() != true) throw error
                continue
            }
            if (gemini && response.code == 404) {
                val compatibilityError = runCatching { response.peekBody(64 * 1024).string() }.getOrDefault("")
                if (GeminiModels.isModelUnavailableError(compatibilityError)) {
                    val unavailableModel = model
                    GeminiModels.markUnavailable(config, unavailableModel)
                    val replacement = runCatching { GeminiModels.alternative(http, config, unavailableModel) }.getOrNull()
                    if (replacement != null && switches < MAX_MODEL_SWITCHES) {
                        response.close()
                        Log.w("JarvisAPI", "Gemini compatibility endpoint reports $unavailableModel unavailable; trying $replacement")
                        status?.invoke("$unavailableModel is unavailable, trying $replacement…")
                        model = replacement
                        switches++
                        continue
                    }
                    response.close()
                    throw IOException("Gemini model '$unavailableModel' is not available for this API key/project. No other usable free-tier model is available; check model access and retry.")
                }
            }
            if (gemini && response.code in setOf(400, 404)) {
                response.close()
                status?.invoke("Switching to Google's native Gemini API…")
                val nativeResponse = executeNativeGemini()
                if (nativeResponse.isSuccessful) return nativeResponse
                if (nativeResponse.code == 404) {
                    val nativeError = runCatching { nativeResponse.peekBody(64 * 1024).string() }.getOrDefault("")
                    if (GeminiModels.isModelUnavailableError(nativeError)) {
                        val unavailableModel = model
                        GeminiModels.markUnavailable(config, unavailableModel)
                        val replacement = runCatching { GeminiModels.alternative(http, config, unavailableModel) }.getOrNull()
                        if (replacement != null && switches < MAX_MODEL_SWITCHES) {
                            nativeResponse.close()
                            Log.w("JarvisAPI", "Gemini native generation does not support $unavailableModel; trying $replacement")
                            status?.invoke("$unavailableModel is unavailable, trying $replacement…")
                            model = replacement
                            switches++
                            continue
                        }
                        nativeResponse.close()
                        throw IOException("Gemini model '$unavailableModel' is not available for native generateContent with this API key/project. No other usable free-tier model is available; check model access and retry.")
                    }
                }
                return nativeResponse
            }
            if (response.code == 429) {
                val body = runCatching { response.peekBody(64 * 1024).string() }.getOrDefault("")
                val limit = GeminiModels.parseLimit(body, response.header("Retry-After"))
                if (gemini && switches < MAX_MODEL_SWITCHES) {
                    // Each Gemini model has its own allowance: move to another one instead of stopping.
                    GeminiModels.markLimited(config, model, if (limit.perDay) GeminiModels.untilDailyReset() else limit.retryAfterMs ?: 60_000L)
                    val other = runCatching { GeminiModels.alternative(http, config, model) }.getOrNull()
                    if (other != null) {
                        response.close()
                        Log.w("JarvisAPI", "Gemini model $model hit its limit; using $other")
                        status?.invoke("$model reached its limit, switching to $other…")
                        model = other
                        switches++
                        continue
                    }
                }
                val wait = limit.retryAfterMs ?: DEFAULT_RATE_WAIT_MS
                if (!limit.perDay && waits == 0 && wait <= MAX_RATE_WAIT_MS) {
                    response.close()
                    status?.invoke("Rate limit reached, trying again in ${(wait + 999) / 1000} seconds…")
                    pause(wait)
                    waits++
                    continue
                }
                response.close()
                throw RateLimited(
                    if (gemini) GeminiModels.limitMessage(limit)
                    else "${config.preset.label} is getting too many requests from your key right now. Give it a minute and try again.",
                )
            }
            return response
        }
    }


    private fun executeNativeGemini(): okhttp3.Response {
        if (config.apiKey.isBlank()) throw ProviderAuthenticationException(config.preset.label, "Missing Google API key", 401)
        val base = config.baseUrl.trimEnd('/').removeSuffix("/openai")
        val pathModel = model.removePrefix("models/")
        val url = "$base/models/$pathModel:generateContent"
        val payload = nativeGeminiRequestBody(buildBody(stream = false))
        val request = Request.Builder().url(url).header("x-goog-api-key", config.apiKey)
            .post(payload.toString().toRequestBody("application/json".toMediaType())).build()
        if (cancelled.get()) throw IOException("Cancelled")
        val call = http.newCall(request)
        activeCall.set(call)
        if (cancelled.get()) call.cancel()
        val response = call.execute()
        val raw = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
            return response.newBuilder().body(raw.toResponseBody("application/json; charset=utf-8".toMediaType())).build()
        }
        val converted = nativeGeminiResponseToOpenAi(JSONObject(raw))
        response.close()
        return okhttp3.Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
            .body(converted.toString().toResponseBody("application/json; charset=utf-8".toMediaType())).build()
    }

    internal fun nativeGeminiRequestBody(openAi: JSONObject): JSONObject {
        val source = openAi.optJSONArray("messages") ?: JSONArray()
        val contents = JSONArray()
        val toolNames = mutableMapOf<String, String>()
        var systemText = ""
        for (i in 0 until source.length()) {
            val message = source.getJSONObject(i)
            when (message.optString("role")) {
                "system" -> systemText = listOf(systemText, message.optString("content")).filter { it.isNotBlank() }.joinToString("\n")
                "assistant" -> {
                    val parts = JSONArray()
                    if (!message.isNull("content") && message.optString("content").isNotBlank()) parts.put(JSONObject().put("text", message.optString("content")))
                    val calls = message.optJSONArray("tool_calls")
                    if (calls != null) for (j in 0 until calls.length()) {
                        val call = calls.getJSONObject(j)
                        val fn = call.optJSONObject("function") ?: continue
                        val id = call.optString("id")
                        val name = fn.optString("name")
                        if (id.isNotBlank()) toolNames[id] = name
                        val args = when (val value = fn.opt("arguments")) {
                            is JSONObject -> value
                            is String -> runCatching { JSONObject(value) }.getOrDefault(JSONObject())
                            else -> JSONObject()
                        }
                        parts.put(JSONObject().put("functionCall", JSONObject().put("name", name).put("args", args)))
                    }
                    if (parts.length() > 0) contents.put(JSONObject().put("role", "model").put("parts", parts))
                }
                "user" -> {
                    val parts = JSONArray()
                    when (val content = message.opt("content")) {
                        is JSONArray -> for (j in 0 until content.length()) {
                            val part = content.optJSONObject(j) ?: continue
                            if (part.optString("type") == "text") parts.put(JSONObject().put("text", part.optString("text")))
                            else if (part.optString("type") == "image_url") {
                                val image = part.optJSONObject("image_url")?.optString("url").orEmpty()
                                val comma = image.indexOf(',')
                                if (image.startsWith("data:") && comma > 0) {
                                    val mime = image.substringAfter("data:").substringBefore(';')
                                    parts.put(JSONObject().put("inlineData", JSONObject().put("mimeType", mime).put("data", image.substring(comma + 1))))
                                }
                            }
                        }
                        else -> parts.put(JSONObject().put("text", content?.toString().orEmpty()))
                    }
                    if (parts.length() > 0) contents.put(JSONObject().put("role", "user").put("parts", parts))
                }
                "tool" -> {
                    val name = toolNames[message.optString("tool_call_id")].orEmpty()
                    if (name.isNotBlank()) {
                        val output = message.optString("content")
                        val response = if (output.startsWith("ERROR: ")) JSONObject().put("error", output.removePrefix("ERROR: ")) else JSONObject().put("result", output)
                        contents.put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject()
                            .put("functionResponse", JSONObject().put("name", name).put("response", response)))))
                    }
                }
            }
        }
        val result = JSONObject().put("contents", contents)
        if (systemText.isNotBlank()) result.put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemText))))
        val generation = JSONObject()
        if (openAi.has("max_tokens")) generation.put("maxOutputTokens", openAi.optInt("max_tokens"))
        if (openAi.has("temperature")) generation.put("temperature", openAi.optDouble("temperature"))
        if (generation.length() > 0) result.put("generationConfig", generation)
        val openAiTools = openAi.optJSONArray("tools")
        if (openAiTools != null && openAiTools.length() > 0) {
            val declarations = JSONArray()
            for (i in 0 until openAiTools.length()) {
                val fn = openAiTools.optJSONObject(i)?.optJSONObject("function") ?: continue
                declarations.put(JSONObject().put("name", fn.optString("name")).put("description", fn.optString("description"))
                    .put("parameters", normalizeGeminiSchema(fn.optJSONObject("parameters") ?: JSONObject().put("type", "object"))))
            }
            if (declarations.length() > 0) {
                result.put("tools", JSONArray().put(JSONObject().put("functionDeclarations", declarations)))
                result.put("toolConfig", JSONObject().put("functionCallingConfig", JSONObject().put("mode", "AUTO")))
            }
        }
        return result
    }

    private fun normalizeGeminiSchema(schema: JSONObject): JSONObject {
        val normalized = JSONObject(schema.toString())
        if (normalized.has("type")) {
            val type = normalized.optString("type").lowercase()
            normalized.put("type", when (type) {
                "object" -> "OBJECT"
                "array" -> "ARRAY"
                "string" -> "STRING"
                "number" -> "NUMBER"
                "integer" -> "INTEGER"
                "boolean" -> "BOOLEAN"
                else -> normalized.optString("type")
            })
        }
        val properties = normalized.optJSONObject("properties")
        if (properties != null) {
            val keys = properties.keys()
            val copy = JSONObject()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = properties.optJSONObject(key)
                copy.put(key, if (value != null) normalizeGeminiSchema(value) else properties.opt(key))
            }
            normalized.put("properties", copy)
        }
        normalized.optJSONObject("items")?.let { normalized.put("items", normalizeGeminiSchema(it)) }
        return normalized
    }

    internal fun nativeGeminiResponseToOpenAi(native: JSONObject): JSONObject {
        val candidates = native.optJSONArray("candidates") ?: JSONArray()
        if (candidates.length() == 0) throw IOException("Gemini returned no response candidates.")
        val candidate = candidates.getJSONObject(0)
        val parts = candidate.optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()
        val message = JSONObject().put("role", "assistant")
        val text = StringBuilder()
        val calls = JSONArray()
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            if (part.has("text")) text.append(part.optString("text"))
            val fn = part.optJSONObject("functionCall")
            if (fn != null) calls.put(JSONObject().put("id", "call_" + UUID.randomUUID().toString().take(12)).put("type", "function")
                .put("function", JSONObject().put("name", fn.optString("name")).put("arguments", (fn.optJSONObject("args") ?: JSONObject()).toString())))
        }
        message.put("content", text.toString())
        if (calls.length() > 0) message.put("tool_calls", calls)
        val finish = when (candidate.optString("finishReason")) {
            "MAX_TOKENS" -> "length"
            "SAFETY", "RECITATION" -> "content_filter"
            else -> if (calls.length() > 0) "tool_calls" else "stop"
        }
        return JSONObject().put("choices", JSONArray().put(JSONObject().put("index", 0).put("message", message).put("finish_reason", finish)))
    }

    @Volatile private var status: ((String) -> Unit)? = null
    override fun onStatus(listener: (String) -> Unit) { status = listener }

    /** Waits [ms], giving up at once if the request is cancelled. */
    private fun pause(ms: Long) {
        val end = System.nanoTime() + ms * 1_000_000
        while (System.nanoTime() < end) {
            if (cancelled.get()) throw IOException("Cancelled")
            Thread.sleep(200)
        }
    }

    /**
     * The bundled Qwen model needs room for both its internal reasoning and the user-visible answer.
     * 160/320 tokens routinely truncated even short replies and tool arguments on-device.
     * Keep a bounded budget to protect phone memory while allowing a complete turn.
     */
    private fun maxTokens(): Int = if (withTools) 1024 else 768

    /**
     * Screen dumps are large and only the latest one matters, so older ones are shortened before
     * sending. This keeps long tasks inside the small context windows local models often have.
     */
    private fun trimmedHistory(): List<JSONObject> {
        val observationIdx = messages.indices.filter { i ->
            val m = messages[i]
            m.optString("role") == "tool" || (m.optString("role") == "user" && m.opt("content") is JSONArray)
        }
        // A cloud model sees its last three screens in full, as in the first versions; the phone's small model one.
        val keep = observationIdx.takeLast(if (onPhone) 1 else KEEP_FULL_OBSERVATIONS).toSet()
        return messages.mapIndexed { i, m ->
            if (i !in observationIdx || i in keep) return@mapIndexed m
            val copy = JSONObject(m.toString())
            when (val c = copy.opt("content")) {
                is String -> copy.put("content", c.substringBefore(SCREEN_MARKER).trim() + "\n(older screen omitted)")
                is JSONArray -> copy.put("content", "(older screenshot omitted)")
            }
            copy
        }
    }

    companion object {
        private const val KEEP_FULL_OBSERVATIONS = 3
        /** How many other Gemini models to try when one hits its limit. */
        private const val MAX_MODEL_SWITCHES = 3
        /** The longest wait for a per-minute limit before giving up; the user is waiting for an answer. */
        private const val MAX_RATE_WAIT_MS = 30_000L
        private const val DEFAULT_RATE_WAIT_MS = 10_000L
        const val SCREEN_MARKER = "=== SCREEN"
        private val SHARED_CLIENT: OkHttpClient by lazy { OkHttpClient.Builder().build() }

        /** The OpenAI "tools" array for [specs]. Also used to warm the local model's prompt cache. */
        fun toolsJson(specs: List<ToolSpec>): JSONArray = JSONArray().apply {
            specs.forEach { spec ->
                put(
                    JSONObject().put("type", "function").put(
                        "function",
                        JSONObject().put("name", spec.name).put("description", spec.description).put("parameters", spec.parameters),
                    ),
                )
            }
        }
    }
}
