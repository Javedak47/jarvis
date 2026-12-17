package com.jarvis.assistant

import android.content.Context
import android.util.Log
import com.jarvis.assistant.ai.AiMode
import com.jarvis.assistant.ai.Endpoints
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** The kind of wire API a provider speaks. */
enum class ApiKind { ANTHROPIC, OPENAI_COMPATIBLE }

/** A built-in provider preset. Every field except [kind] can be overridden by the user. */
data class ProviderPreset(
    val id: String,
    val label: String,
    val kind: ApiKind,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val needsKey: Boolean,
    val advancedOnly: Boolean = false,
)

val PROVIDERS = listOf(
    ProviderPreset("anthropic", "Claude (Anthropic)", ApiKind.ANTHROPIC, "https://api.anthropic.com", "claude-sonnet-4-6", true),
    ProviderPreset("openai", "OpenAI", ApiKind.OPENAI_COMPATIBLE, "https://api.openai.com/v1", "gpt-4o-mini", true),
    ProviderPreset("lmstudio", "LM Studio (Advanced · optional)", ApiKind.OPENAI_COMPATIBLE, "", "local-model", false, advancedOnly = true),
    ProviderPreset("ollama", "Ollama (Advanced · optional)", ApiKind.OPENAI_COMPATIBLE, "", "qwen2.5:14b", false, advancedOnly = true),
    ProviderPreset("openrouter", "OpenRouter", ApiKind.OPENAI_COMPATIBLE, "https://openrouter.ai/api/v1", "openrouter/free", true),
    // "auto": Jarvis picks the newest supported Gemini model for the key (see GeminiModels); a model ID can still be typed.
    ProviderPreset("gemini", "Google Gemini", ApiKind.OPENAI_COMPATIBLE, "https://generativelanguage.googleapis.com/v1beta/openai", "auto", true),
    ProviderPreset("groq", "Groq", ApiKind.OPENAI_COMPATIBLE, "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile", true),
    ProviderPreset("nvidia", "NVIDIA NIM", ApiKind.OPENAI_COMPATIBLE, "https://integrate.api.nvidia.com/v1", "meta/llama-3.3-70b-instruct", true),
    ProviderPreset("custom", "Custom (OpenAI-compatible)", ApiKind.OPENAI_COMPATIBLE, "https://localhost:8080/v1", "", false),
)

/** A model the user has saved. Several can exist; one is primary, the rest are fallbacks in order. */
data class ModelProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val providerId: String,
    val baseUrl: String,
    val apiKey: String,
    val model: String,
    val effort: String = "medium",
    internal val runtimeClient: OkHttpClient? = null,
) {
    val preset get() = PROVIDERS.firstOrNull { it.id == providerId } ?: PROVIDERS.last()
    fun toConfig(): ProviderConfig {
        val fixed = preset.needsKey
        val url = if (fixed) preset.defaultBaseUrl else baseUrl
        val key = when {
            fixed && !Endpoints.sameOrigin(baseUrl, url) -> ""
            !fixed && providerId != "custom" -> ""
            else -> apiKey
        }
        return ProviderConfig(preset, url, key, model, if (preset.kind == ApiKind.ANTHROPIC) effort else "", runtimeClient)
    }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("provider", providerId).put("base", baseUrl)
        .put("key", apiKey).put("keyProvider", providerId).put("keyOrigin", Endpoints.credentialOrigin(baseUrl))
        .put("model", model).put("effort", effort)

    companion object {
        /**
         * Migrate only provider model IDs that their vendors have retired. User-defined models and
         * unrelated providers are left untouched. Gemini uses "auto" so each API key resolves a
         * model from its own currently available model catalog.
         */
        internal fun migrateModelId(providerId: String, model: String): String {
            val id = model.removePrefix("models/")
            return when (providerId) {
                "gemini" -> if (id == "gemini-4-argon") "auto" else model
                "openai" -> when (id) {
                    "gpt-6.2-sol", "gpt-6.1-terra", "gpt-6-luna",
                    "gpt-5", "gpt-5-2025-08-07", "gpt-5-mini", "gpt-5-mini-2025-08-07",
                    "gpt-5-nano", "gpt-5-nano-2025-08-07", "gpt-5-pro", "gpt-5-pro-2025-10-06" -> "gpt-4o-mini"
                    else -> model
                }
                "anthropic" -> when (id) {
                    "claude-opus-5", "claude-opus-5-5", "claude-sonnet-5", "claude-sonnet-5-5",
                    "claude-fable-5", "claude-fable-5-1" -> "claude-sonnet-4-6"
                    else -> model
                }
                "openrouter" -> if (id == "anthropic/claude-opus-5-5") "openrouter/free" else model
                "groq" -> when (id) {
                    "openai/gpt-oss-120b", "openai/gpt-oss-20b", "llama-3.1-8b-instant" -> "llama-3.3-70b-versatile"
                    "qwen/qwen3.6-27b" -> "qwen/qwen3.8-27b"
                    else -> model
                }
                else -> model
            }
        }

        fun fromJson(o: JSONObject) = ModelProfile(
            o.getString("id"), o.optString("name"), o.optString("provider", "custom"), o.optString("base"),
            o.optString("key").takeIf {
                // Models saved before keys were tied to their provider and address have neither field; their key was
                // saved with this provider and address, so it is kept (it was silently dropped, which made a working
                // Gemini model report "no API key" after updating).
                !o.has("keyProvider") || (o.optString("keyProvider") == o.optString("provider") &&
                    o.optString("keyOrigin") == Endpoints.credentialOrigin(o.optString("base")))
            }.orEmpty(), migrateModelId(o.optString("provider", "custom"), o.optString("model")), o.optString("effort", "medium"),
        )
    }
}

internal fun editedApiKey(
    existing: ModelProfile?,
    providerId: String,
    baseUrl: String,
    enteredKey: String,
    clearApiKey: Boolean,
): String {
    if (clearApiKey || enteredKey.isNotBlank()) return enteredKey
    return existing?.takeIf {
        it.providerId == providerId && Endpoints.sameOrigin(it.baseUrl, baseUrl)
    }?.apiKey.orEmpty()
}

internal fun profileWithPreservedApiKey(existing: ModelProfile?, edited: ModelProfile, clearApiKey: Boolean): ModelProfile =
    edited.copy(apiKey = editedApiKey(existing, edited.providerId, edited.baseUrl, edited.apiKey, clearApiKey))

internal fun customRemoteKeyMissing(profile: ModelProfile): Boolean =
    profile.providerId == "custom" && !Endpoints.isLoopback(profile.baseUrl) && profile.apiKey.isBlank()

/** Resolved settings for the provider the agent should talk to. */
data class ProviderConfig(
    val preset: ProviderPreset,
    val baseUrl: String,
    val apiKey: String,
    val model: String,
    /** Claude only: "low" | "medium" | "high" | "xhigh" | "max" | "" (omit). */
    val effort: String,
    internal val runtimeClient: OkHttpClient? = null,
    internal val networkAvailable: (() -> Boolean)? = null,
)

class Settings(context: Context, preferencesName: String = "jarvis") {
    private val prefs = context.applicationContext.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)

    /** SharedPreferences.getString throws when a legacy/corrupt value has another stored type. */
    private fun stringPref(key: String, default: String): String = try {
        prefs.getString(key, default) ?: default
    } catch (e: ClassCastException) {
        Log.w("JarvisSettings", "Ignoring non-string preference '$key'; using its default.", e)
        default
    }

    private fun nullableStringPref(key: String): String? = try {
        prefs.getString(key, null)
    } catch (e: ClassCastException) {
        Log.w("JarvisSettings", "Ignoring non-string preference '$key'.", e)
        null
    }
    private val secrets = SecretStore()

    /** True when any encrypted credential could not be opened with the current Android Keystore key. */
    var credentialDecryptionFailed: Boolean
        get() = prefs.getBoolean("credential_decryption_failed", false)
        private set(value) { prefs.edit().putBoolean("credential_decryption_failed", value).apply() }

    init {
        // One-time migration to the system voice profile. Language remains user-selectable.
        if (!prefs.getBoolean("ultron_voice_migrated", false)) {
            prefs.edit()
                .putString("voice_engine", "system")
                .putString("speech_lang", "auto")
                .putFloat("voice_speed", 0.92f)
                .putBoolean("ultron_voice_migrated", true)
                .apply()
        }
        // Older releases enabled screenshots by default. Reset that legacy default once so every upgrade
        // requires a fresh, explicit opt-in before screen content can be sent to an AI provider.
        if (!prefs.getBoolean("screenshots_privacy_migrated", false)) {
            prefs.edit().putBoolean("screenshots", false).putBoolean("screenshots_privacy_migrated", true).apply()
        }
    }

    var maxSteps: Int
        get() = prefs.getInt("max_steps", 40)
        set(v) = prefs.edit().putInt("max_steps", v).apply()

    /** Whether the model may request screenshots (needs a vision-capable model and Android 11+). */
    var allowScreenshots: Boolean
        get() = prefs.getBoolean("screenshots", false) // privacy-first: screen sharing must be explicitly enabled
        set(v) = prefs.edit().putBoolean("screenshots", v).apply()

    var customWakePhrase: String
        get() = stringPref("custom_wake_phrase", "")
        set(v) = prefs.edit().putString("custom_wake_phrase", v).apply()

    val wakePromptPhrase get() = customWakePhrase.ifEmpty { com.jarvis.assistant.voice.WakePhrase.DEFAULT }

    var wakeWordEnabled: Boolean
        get() = prefs.getBoolean("wake_enabled", true)
        set(v) = prefs.edit().putBoolean("wake_enabled", v).apply()

    /** Whether the user has Jarvis switched on. Only the user changes this, so "Turn off" sticks. */
    var switchedOn: Boolean
        get() = prefs.getBoolean("switched_on", false)
        set(v) = prefs.edit().putBoolean("switched_on", v).apply()

    var startOnBoot: Boolean
        get() = prefs.getBoolean("boot", false)
        set(v) = prefs.edit().putBoolean("boot", v).apply()

    /** Free-form facts the agent should know, e.g. "My wife is saved as 'Amaka' in WhatsApp". */
    var personalNotes: String
        get() = stringPref("notes", "")
        set(v) = prefs.edit().putString("notes", v).apply()

    /** The user's own app tips, one per line as "App name: tip". See [com.jarvis.assistant.agent.AppTips]. */
    var appTips: String
        get() = stringPref("app_tips", "")
        set(v) = prefs.edit().putString("app_tips", v).apply()

    /** Show the task island at the top of the screen while Jarvis works. */
    var showIsland: Boolean
        get() = prefs.getBoolean("island", true)
        set(v) = prefs.edit().putBoolean("island", v).apply()

    /** Show the floating bubble over other apps (tap to talk). */
    var showBubble: Boolean
        get() = prefs.getBoolean("bubble", true)
        set(v) = prefs.edit().putBoolean("bubble", v).apply()

    /** Where the bubble was left: which side, and how far down the screen (0 top, 1 bottom). */
    var bubbleOnLeft: Boolean
        get() = prefs.getBoolean("bubble_left", false)
        set(v) = prefs.edit().putBoolean("bubble_left", v).apply()

    var bubbleY: Float
        get() = prefs.getFloat("bubble_y", 0.4f)
        set(v) = prefs.edit().putFloat("bubble_y", v).apply()

    var onboarded: Boolean
        get() = prefs.getBoolean("onboarded", false)
        set(v) = prefs.edit().putBoolean("onboarded", v).apply()

    // ---- Models ----

    /** Try the next saved model if the primary one fails mid-task. */
    var fallbackEnabled: Boolean
        get() = prefs.getBoolean("fallback", false)
        set(v) = prefs.edit().putBoolean("fallback", v).apply()

    fun profiles(): List<ModelProfile> {
        migrateLegacyProvider()
        val raw = stringPref("profiles", "[]")
        val arr = try {
            JSONArray(raw)
        } catch (error: Exception) {
            backupCorruptProfiles(raw, "invalid profile-list JSON")
            Log.w("JarvisSettings", "Saved model list is malformed; no profiles could be loaded.", error)
            return emptyList()
        }
        val profiles = mutableListOf<ModelProfile>()
        val validStoredEntries = mutableListOf<JSONObject>()
        var skippedCorruptEntry = false
        for (index in 0 until arr.length()) {
            try {
                val stored = arr.optJSONObject(index) ?: throw IllegalArgumentException("Profile entry is not a JSON object")
                val decoded = JSONObject(stored.toString()).put("key", decryptSecret(stored.optString("key"), "model profile"))
                val profile = ModelProfile.fromJson(decoded)
                require(profile.id.isNotBlank()) { "Profile id is blank" }
                require(PROVIDERS.any { it.id == profile.providerId }) { "Unknown model provider" }
                require(profile.model.isNotBlank()) { "Model id is blank" }
                profiles += profile
                validStoredEntries += stored
            } catch (error: Exception) {
                skippedCorruptEntry = true
                Log.w("JarvisSettings", "Skipping invalid saved model entry at index $index.", error)
            }
        }
        if (skippedCorruptEntry) backupCorruptProfiles(raw, "one or more invalid profile entries")
        val modelIdsMigrated = validStoredEntries.any { stored ->
            ModelProfile.migrateModelId(stored.optString("provider", "custom"), stored.optString("model")) != stored.optString("model")
        }
        val plaintextKeys = validStoredEntries.any { stored ->
            val key = stored.optString("key")
            key.isNotEmpty() && !key.startsWith(SecretStore.PREFIX)
        }
        if (modelIdsMigrated || plaintextKeys) writeProfiles(profiles)
        return profiles
    }

    private fun backupCorruptProfiles(raw: String, reason: String) {
        prefs.edit().putString("profiles_corrupt_backup", raw).putString("profiles_corrupt_reason", reason).apply()
    }

    var primaryId: String?
        get() = nullableStringPref("primary")?.takeIf { id -> profiles().any { it.id == id } } ?: profiles().firstOrNull()?.id
        set(v) = prefs.edit().putString("primary", v).apply()

    fun primary(): ModelProfile? = profiles().let { all -> all.firstOrNull { it.id == primaryId } ?: all.firstOrNull() }

    /** Primary first, then the others in the order they were added. */
    fun modelsInOrder(): List<ModelProfile> {
        val all = profiles()
        val p = primary() ?: return all
        return listOf(p) + all.filter { it.id != p.id }
    }

    fun saveProfile(profile: ModelProfile) = saveProfile(profile, clearApiKey = false)

    fun saveProfile(profile: ModelProfile, clearApiKey: Boolean) {
        require(clearApiKey || !customRemoteKeyMissing(profile)) { "Remote Custom servers require an API key." }
        val all = profiles().toMutableList()
        val i = all.indexOfFirst { it.id == profile.id }
        val safeProfile = profileWithPreservedApiKey(all.getOrNull(i), profile, clearApiKey)
        if (i >= 0) all[i] = safeProfile else all += safeProfile
        writeProfiles(all)
        if (safeProfile.apiKey.isNotBlank()) credentialDecryptionFailed = false
        if (all.size == 1) primaryId = safeProfile.id
    }

    fun deleteProfile(id: String) {
        writeProfiles(profiles().filter { it.id != id })
        if (nullableStringPref("primary") == id) primaryId = profiles().firstOrNull()?.id
    }

    private fun writeProfiles(list: List<ModelProfile>) {
        val previousProfiles = runCatching {
            JSONArray(stringPref("profiles", "[]"))
        }.getOrDefault(JSONArray())
        val previousById = buildMap<String, JSONObject> {
            for (index in 0 until previousProfiles.length()) {
                val previous = previousProfiles.optJSONObject(index) ?: continue
                val id = previous.optString("id")
                if (id.isNotBlank()) put(id, previous)
            }
        }
        val stored = JSONArray(list.map { profile ->
            val previousKey = previousById[profile.id]?.optString("key").orEmpty()
            // A failed decrypt is represented in memory as an empty string so the app can
            // continue safely. Preserve only ciphertext that is actually unreadable; this
            // protects it during unrelated edits without blocking an intentional key clear.
            val unreadablePreviousKey = profile.apiKey.isEmpty() &&
                previousKey.startsWith(SecretStore.PREFIX) &&
                runCatching { secrets.decrypt(previousKey) }.isFailure
            val keyToStore = if (unreadablePreviousKey) previousKey else secrets.encrypt(profile.apiKey)
            profile.toJson().put("key", keyToStore)
        })
        prefs.edit().putString("profiles", stored.toString()).apply()
    }

    /** A lost or invalidated Keystore key must not crash the whole app; the user can re-enter that credential. */
    private fun decryptSecret(value: String, purpose: String): String = try {
        secrets.decrypt(value)
    } catch (e: Exception) {
        Log.e("JarvisSettings", "Stored $purpose credential could not be decrypted; re-enter it in Settings.", e)
        credentialDecryptionFailed = true
        ""
    }

    /** Earlier versions stored one setting per provider; turn any that were filled in into profiles. */
    private fun migrateLegacyProvider() {
        if (prefs.contains("profiles")) return
        val migrated = PROVIDERS.mapNotNull { p ->
            val key = stringPref("p.${p.id}.key", "")
            val model = nullableStringPref("p.${p.id}.model")
            if (key.isBlank() && (p.needsKey || model == null)) return@mapNotNull null
            ModelProfile(
                name = p.label.substringBefore(" ("), providerId = p.id,
                baseUrl = nullableStringPref("p.${p.id}.base") ?: p.defaultBaseUrl, apiKey = key,
                model = model ?: p.defaultModel, effort = stringPref("p.${p.id}.effort", "medium").ifEmpty { "medium" },
            )
        }
        val legacyPrimary = nullableStringPref("provider")
        writeProfiles(migrated)
        prefs.edit()
            .putString("primary", migrated.firstOrNull { it.providerId == legacyPrimary }?.id ?: migrated.firstOrNull()?.id)
            .apply()
        // Remove legacy per-provider plaintext credentials after the encrypted profile copy is saved.
        prefs.edit().apply {
            PROVIDERS.forEach { remove("p.${it.id}.key") }
        }.apply()
    }

    // ---- Voice ----

    /**
     * "kokoro" (natural on-device neural voice), "system" (Android text-to-speech), or the id of a
     * cloud voice in [CLOUD_VOICES] ("openai", "gemini", "elevenlabs", "fish", "custom").
     */
    var voiceEngine: String
        get() = stringPref("voice_engine", "system")
        set(v) = prefs.edit().putString("voice_engine", v).apply()

    var kokoroSpeaker: Int
        get() = prefs.getInt("kokoro_sid", KOKORO_VOICES.first().sid)
        set(v) = prefs.edit().putInt("kokoro_sid", v).apply()

    var voiceSpeed: Float
        get() = prefs.getFloat("voice_speed", 1.0f)
        set(v) = prefs.edit().putFloat("voice_speed", v).apply()

    // ---- Cloud voices ----

    fun cloudVoice(id: String): CloudVoiceConfig {
        val preset = CLOUD_VOICES.first { it.id == id }
        val storedKey = stringPref("tts_${id}_key", "")
        val decodedKey = decryptSecret(storedKey, "cloud voice")
        if (decodedKey.isNotEmpty() && !storedKey.startsWith("enc:v1:")) {
            prefs.edit().putString("tts_${id}_key", secrets.encrypt(decodedKey)).apply()
        }
        return CloudVoiceConfig(
            id = id,
            apiKey = decodedKey.ifEmpty {
                when (id) {
                    "openai" -> keyFromModels("openai")
                    "gemini" -> keyFromModels("gemini")
                    else -> ""
                }
            },
            model = stringPref("tts_${id}_model", "").ifEmpty { preset.defaultModel },
            voice = nullableStringPref("tts_${id}_voice") ?: preset.defaultVoice,
            baseUrl = if (preset.editableUrl) stringPref("tts_${id}_url", "").ifEmpty { preset.defaultBaseUrl } else preset.defaultBaseUrl,
        )
    }

    fun saveCloudVoice(c: CloudVoiceConfig) {
        prefs.edit()
            .putString("tts_${c.id}_key", secrets.encrypt(c.apiKey.trim()))
            .putString("tts_${c.id}_model", c.model.trim())
            .putString("tts_${c.id}_voice", c.voice.trim())
            .putString("tts_${c.id}_url", c.baseUrl.trim().trimEnd('/'))
            .apply()
    }

    /** Re-use the key of an OpenAI or Gemini model the user already added, so they don't have to paste it twice. */
    private fun keyFromModels(provider: String): String =
        modelsInOrder().filter { it.providerId == provider }.firstNotNullOfOrNull { it.toConfig().apiKey.ifBlank { null } }.orEmpty()

    // ---- Conversation ----

    /** Let the user talk over Jarvis to interrupt it (the microphone stays on while it speaks). */
    var interruptByTalking: Boolean
        get() = prefs.getBoolean("barge_in", true)
        set(v) = prefs.edit().putBoolean("barge_in", v).apply()

    /** After answering, keep listening for a few seconds so a follow-up needs no wake word. */
    var followUp: Boolean
        get() = prefs.getBoolean("follow_up", true)
        set(v) = prefs.edit().putBoolean("follow_up", v).apply()

    /** Manual microphone sensitivity multiplier (0.5..2.0); higher values lower the speech threshold. */
    var micSensitivity: Float
        get() = prefs.getFloat("mic_sensitivity", 1.0f).coerceIn(0.5f, 2.0f)
        set(v) = prefs.edit().putFloat("mic_sensitivity", v.coerceIn(0.5f, 2.0f)).apply()

    /** Learn room noise while idle; false uses the manual sensitivity against a conservative fixed floor. */
    var autoAdaptiveMic: Boolean
        get() = prefs.getBoolean("mic_auto_adaptive", true)
        set(v) = prefs.edit().putBoolean("mic_auto_adaptive", v).apply()

    // ---- Assistant behaviour ----

    /** AUTO, ONLINE or OFFLINE. Controls which model answers; simple phone actions never use a model. */
    var aiMode: AiMode
        get() = AiMode.parse(nullableStringPref("ai_mode"))
        set(v) = prefs.edit().putString("ai_mode", v.name).apply()

    /** Explicit opt-in for direct in-app web retrieval over the phone's Wi-Fi/mobile data. Off by default. */
    var phoneInternetSearchEnabled: Boolean
        get() = prefs.getBoolean("phone_internet_search_enabled", false)
        set(v) {
            prefs.edit().putBoolean("phone_internet_search_enabled", v).apply()
            if (!v) analyzeSearchWithAi = false
        }

    /** Send retrieved snippets to the selected AI model for analysis only after separate consent. */
    var analyzeSearchWithAi: Boolean
        get() = prefs.getBoolean("analyze_search_with_ai", false)
        set(v) = prefs.edit().putBoolean("analyze_search_with_ai", v).apply()

    /** "auto", "hi", or "en": recognition preference and reply-language instruction. */
    var speechLanguage: String
        get() = stringPref("speech_lang", "auto").let { if (it in setOf("auto", "hi", "en")) it else "auto" }
        set(v) = prefs.edit().putString("speech_lang", v.takeIf { it in setOf("auto", "hi", "en") } ?: "auto").apply()

    /** Ask before placing calls or sending messages. */
    var confirmSensitive: Boolean
        get() = prefs.getBoolean("confirm_sensitive", true)
        set(v) = prefs.edit().putBoolean("confirm_sensitive", v).apply()

    /** Let cloud models see memories you asked Jarvis to keep. Off by default: memories stay on the phone. */
    var shareMemoryWithCloud: Boolean
        get() = prefs.getBoolean("share_memory_cloud", false)
        set(v) = prefs.edit().putBoolean("share_memory_cloud", v).apply()

    // ---- Local model server (llama-server in Termux) ----

    /** Start the local server through Termux when it is needed and not running. */
    var localServerAutoStart: Boolean
        get() = prefs.getBoolean("local_autostart", true)
        set(v) = prefs.edit().putBoolean("local_autostart", v).apply()

    /** Script installed by termux/install-termux.sh. Must be an absolute path inside Termux. */
    var termuxScriptPath: String
        get() = stringPref("termux_script", DEFAULT_TERMUX_SCRIPT)
        set(v) = prefs.edit().putString("termux_script", v.ifBlank { DEFAULT_TERMUX_SCRIPT }).apply()

    /** Local date (yyyy-MM-dd) of the last daily greeting. Kept across restarts so Jarvis greets once per day. */
    var lastGreetingDate: String?
        get() = nullableStringPref("last_greeting_date")
        set(v) = prefs.edit().putString("last_greeting_date", v).apply()

    /** Speak a chat answer sentence by sentence as it is written, instead of waiting for the whole answer. */
    var streamReplies: Boolean
        get() = prefs.getBoolean("stream_replies", true)
        set(v) = prefs.edit().putBoolean("stream_replies", v).apply()

    /** Save the latest 100 eligible tasks and their replay steps on this device. */
    var rememberTasks: Boolean
        get() = prefs.getBoolean("remember_tasks", true)
        set(v) = prefs.edit().putBoolean("remember_tasks", v).apply()

    // ---- On-device model runtime (llama-server shipped inside the app) ----

    /** Use the model server that ships inside the app. Turn off to rely on Termux or cloud models only. */
    var embeddedRuntimeEnabled: Boolean
        get() = prefs.getBoolean("embedded_runtime", true)
        set(v) = prefs.edit().putBoolean("embedded_runtime", v).apply()

    /** Random key the app uses to talk to its own model server; no other app knows it. */
    var runtimeApiKey: String
        get() {
            val stored = stringPref("runtime_key", "")
            val decoded = decryptSecret(stored, "local runtime")
            if (decoded.isNotEmpty() && !stored.startsWith("enc:v1:")) {
                prefs.edit().putString("runtime_key", secrets.encrypt(decoded)).apply()
            }
            return decoded
        }
        set(v) = prefs.edit().putString("runtime_key", secrets.encrypt(v)).apply()

    /** Minutes without a request before the model is unloaded to free about 1 GB of memory. 0 = keep it loaded. */
    var runtimeKeepWarmMinutes: Int
        get() = prefs.getInt("runtime_keep_warm_min", 20)
        set(v) = prefs.edit().putInt("runtime_keep_warm_min", v.coerceAtLeast(0)).apply()

    /** Allow the 1 GB model download on mobile data. Off by default: it waits for Wi-Fi. */
    var downloadModelOnMobile: Boolean
        get() = prefs.getBoolean("model_download_mobile", false)
        set(v) = prefs.edit().putBoolean("model_download_mobile", v).apply()

    companion object {
        const val DEFAULT_TERMUX_SCRIPT = "/data/data/com.termux/files/home/.jarvis/start-llama.sh"
    }
}

data class CloudVoiceConfig(val id: String, val apiKey: String, val model: String, val voice: String, val baseUrl: String)

data class CloudVoicePreset(
    val id: String,
    val name: String,
    val defaultModel: String,
    val defaultVoice: String,
    val defaultBaseUrl: String,
    /** Where to get a key. */
    @androidx.annotation.StringRes val keyHint: Int,
    /** What to put in the voice field. */
    @androidx.annotation.StringRes val voiceHint: Int,
    val needsKey: Boolean = true,
    val editableUrl: Boolean = false,
)

/** Voices that run in the cloud. Audio streams back as it's generated, so speech starts quickly. */
val CLOUD_VOICES = listOf(
    CloudVoicePreset(
        "openai", "OpenAI", "gpt-4o-mini-tts", "onyx", "https://api.openai.com/v1",
        keyHint = R.string.openai_key_hint,
        voiceHint = R.string.openai_voice_hint,
    ),
    CloudVoicePreset(
        // Gemini's own voices. "auto" picks the newest speech model for the key; the key of a Gemini model is reused.
        "gemini", "Google Gemini", "auto", "Charon", "https://generativelanguage.googleapis.com/v1beta",
        keyHint = R.string.gemini_voice_key_hint,
        voiceHint = R.string.gemini_voice_voice_hint,
    ),
    CloudVoicePreset(
        "elevenlabs", "ElevenLabs", "eleven_flash_v2_5", "JBFqnCBsd6RMkjVDRZzb", "https://api.elevenlabs.io/v1",
        keyHint = R.string.elevenlabs_key_hint,
        voiceHint = R.string.elevenlabs_voice_hint,
    ),
    CloudVoicePreset(
        "fish", "Fish Audio", "s2.1-pro", "", "https://api.fish.audio/v1",
        keyHint = R.string.fish_key_hint,
        voiceHint = R.string.fish_voice_hint,
    ),
    CloudVoicePreset(
        "custom", "Custom", "tts-1", "alloy", "https://192.168.1.10:8880/v1",
        keyHint = R.string.custom_voice_key_hint,
        voiceHint = R.string.custom_voice_voice_hint,
        needsKey = false, editableUrl = true,
    ),
)

data class KokoroVoice(val sid: Int, val name: String, val accent: String)

/** Speakers in the kokoro-en-v0_19 model; sid is the model's speaker id. British male first: it suits Jarvis. */
val KOKORO_VOICES = listOf(
    KokoroVoice(9, "George", "British male"),
    KokoroVoice(10, "Lewis", "British male"),
    KokoroVoice(7, "Emma", "British female"),
    KokoroVoice(8, "Isabella", "British female"),
    KokoroVoice(5, "Adam", "American male"),
    KokoroVoice(6, "Michael", "American male"),
    KokoroVoice(1, "Bella", "American female"),
    KokoroVoice(2, "Nicole", "American female"),
    KokoroVoice(3, "Sarah", "American female"),
    KokoroVoice(4, "Sky", "American female"),
    KokoroVoice(0, "Default", "American female"),
)
