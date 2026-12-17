package com.jarvis.assistant.ai

import android.content.Context
import android.os.SystemClock
import com.jarvis.assistant.ModelProfile
import com.jarvis.assistant.Settings
import com.jarvis.assistant.memory.MemoryStore
import com.jarvis.assistant.runtime.EmbeddedRuntime
import com.jarvis.assistant.runtime.RuntimeConfig
import com.jarvis.assistant.voice.SpeechIntent
import com.jarvis.assistant.voice.SpeechRecognitionPolicy
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Online / offline / automatic routing between cloud providers and the local model, with a circuit breaker so a dead
 * provider is skipped instead of waited on, and with the local server started on demand.
 */
class AiRouter(
    private val context: Context,
    private val settings: Settings,
    private val server: LocalServerManager,
    private val memory: () -> MemoryStore?,
    private val runtime: EmbeddedRuntime? = null,
) : ModelGate {
    private val breaker = CircuitBreaker(SystemClock::elapsedRealtime)
    private val credentialFingerprints = HashMap<String, Int>()
    private val startingInBackground = AtomicBoolean(false)

    /** The model server that ships inside the app, as a profile. It is tried before the user's own local profiles. */
    private fun builtin(): ModelProfile? {
        val rt = runtime ?: return null
        if (!settings.embeddedRuntimeEnabled || !rt.isSupported()) return null
        return ModelProfile(
            id = RuntimeConfig.BUILTIN_PROFILE_ID, name = "On-device Qwen", providerId = "custom",
            baseUrl = rt.baseUrl(), apiKey = rt.apiKey(), model = RuntimeConfig.MODEL_NAME, effort = "", runtimeClient = rt.client,
        )
    }

    override fun plan(task: String, kind: TaskKind): List<ModelProfile> {
        // Do not send ordinary conversation or untrusted fragments into the phone-control agent.
        // Explicit device actions (including sensitive ones) still enter the agent's confirmation gates.
        if (kind == TaskKind.AGENT) {
            val intent = SpeechRecognitionPolicy.classifyIntent(task)
            if (intent == SpeechIntent.CONVERSATION || intent == SpeechIntent.AMBIGUOUS) return emptyList()
        }
        val embedded = builtin()
        val online = Connectivity.canUseCloud(context, settings.aiMode)
        val configuredProfiles = settings.modelsInOrder()
            .filter { it.id != RuntimeConfig.BUILTIN_PROFILE_ID }
            // LAN-hosted developer runtimes remain available, but are only routed when the user
            // explicitly makes that profile primary. They are never an implicit phone-local brain.
            .filter { !it.preset.advancedOnly || it.id == settings.primaryId }
        synchronized(credentialFingerprints) {
            configuredProfiles.forEach { profile ->
                val fingerprint = profile.apiKey.hashCode()
                val previous = credentialFingerprints.put(profile.id, fingerprint)
                if (previous != null && previous != fingerprint) breaker.reset(profile.id)
            }
            credentialFingerprints.keys.retainAll(configuredProfiles.map { it.id }.toSet())
        }
        val saved = selectSavedProfiles(
            configuredProfiles,
            settings.aiMode,
            online,
            settings.fallbackEnabled,
        )
        // OFFLINE and AUTO-without-internet filter cloud profiles before the fallback limit.
        val all = listOfNotNull(embedded) + saved
        val byId = all.associateBy { it.id }
        val candidates = all.map { Candidate(it.id, Endpoints.isLocal(it.baseUrl)) }
        val ordered = RoutePolicy.order(candidates, settings.aiMode, online, kind, task, breaker)
        return ordered.mapNotNull { byId[it.id] }
    }

    override fun ready(profile: ModelProfile, hasAlternative: Boolean, status: (String) -> Unit): Boolean {
        if (profile.runtimeClient != null) return builtinReady(hasAlternative, status)
        val baseUrl = profile.toConfig().baseUrl
        val local = Endpoints.isLocal(baseUrl)
        // OFFLINE is strictly on-device: never contact cloud or another device on the LAN.
        if (settings.aiMode == AiMode.OFFLINE && !Endpoints.isLoopback(baseUrl)) {
            status("Offline mode uses only the on-device model. Enable a local model on this phone first.")
            return false
        }
        // Offline mode must not reach cloud endpoints. Plain HTTP is allowed only on loopback;
        // local-network endpoints must use HTTPS so credentials are not sent in cleartext.
        if (!Connectivity.canUseCloud(context, settings.aiMode, recheckSoftFallback = false) && !local) {
            status("Without internet, Jarvis can use only this phone or a local-network model.")
            return false
        }
        if (!Endpoints.secure(baseUrl) && !Endpoints.isLoopback(baseUrl)) {
            status("This model needs HTTPS unless it is running on this phone.")
            return false
        }
        if (!Endpoints.isLoopback(profile.baseUrl)) return true
        return server.prepare(profile.baseUrl, hasAlternative, status)
    }

    override fun report(profile: ModelProfile, ok: Boolean) {
        if (ok) breaker.success(profile.id) else breaker.failure(profile.id)
    }

    override fun reportAuthenticationFailure(profile: ModelProfile) {
        breaker.authenticationFailure(profile.id)
    }

    /**
     * Fail closed until conversation-scoped memory is implemented end-to-end.
     *
     * Both CHAT and PHONE_AGENT prompts call this gate. The current databases do not
     * attach a conversation owner to durable facts/preferences, so returning any rows
     * here could disclose one conversation's private memory to another conversation.
     * Keep command aliases/corrections available through their dedicated routing APIs;
     * this guard only disables private memory injection into model prompts.
     */
    override fun memoryContext(task: String, profile: ModelProfile, conversationId: String?): String = try {
        memory()?.promptContextForConversation(
            task = task,
            toLocal = profile.runtimeClient != null,
            shareWithCloud = settings.shareMemoryWithCloud,
            conversationId = conversationId,
        ).orEmpty()
    } catch (_: RuntimeException) {
        ""
    }

    private fun builtinReady(hasAlternative: Boolean, status: (String) -> Unit): Boolean {
        val rt = runtime ?: return false
        if (!rt.hasModel()) {
            if (settings.aiMode == AiMode.OFFLINE) {
                status("Download the on-device model in Settings to use Offline mode.")
                return false
            }
            // Prepare the local fallback even when a cloud profile is saved: a saved profile may have
            // an expired/decryption-failed key, be rate-limited, or be unreachable when the user goes offline.
            // startDownloadIfNeeded enforces connectivity and the user's mobile-data preference.
            if (shouldAttemptBuiltinDownload(hasModel = false)) {
                rt.startDownloadIfNeeded(settings.downloadModelOnMobile)
                status(rt.status.detail.ifBlank { "The on-device model is still downloading." })
            }
            return false
        }
        if (rt.health() == ServerHealth.State.OK) { rt.touch(); return true }
        if (hasAlternative) {
            // Another model can answer now; bring this one up in the background for the next question.
            if (startingInBackground.compareAndSet(false, true)) {
                Thread({ try { rt.ensureRunning() } finally { startingInBackground.set(false) } }, "jarvis-runtime-start")
                    .apply { isDaemon = true }.start()
            }
            return false
        }
        status("Starting my on-device model…")
        return rt.ensureRunning()
    }

    /** True when a cloud model is saved, so the on-device model is only a fallback. */
    fun hasCloudModel(): Boolean =
        settings.modelsInOrder().any { it.id != RuntimeConfig.BUILTIN_PROFILE_ID && !Endpoints.isLocal(it.baseUrl) }

    /** Whether the on-device model is the one that will answer first, so loading it ahead of time pays off. */
    fun localFirst(): Boolean = settings.aiMode != AiMode.ONLINE || !Connectivity.isOnline(context) || !hasCloudModel()

    fun emptyPlanReason(): String {
        val profiles = settings.modelsInOrder()
        return routingFailureMessage(
            hasProfiles = profiles.isNotEmpty(),
            hasMissingKey = profiles.any { it.preset.needsKey && it.toConfig().apiKey.isBlank() },
            validatedInternet = Connectivity.canUseCloud(context, settings.aiMode),
            localAvailable = profiles.any { Endpoints.isLocal(it.baseUrl) } || builtin() != null,
            offlineMode = settings.aiMode == AiMode.OFFLINE,
        )
    }

    /** Why the local model could not be used, for the spoken error message. */
    fun localFailureHint(): String {
        val rt = runtime
        if (rt != null && builtin() != null) {
            val d = rt.status.detail
            if (d.isNotBlank()) return d
        }
        return server.explainFailure()
    }
}


/** Selects eligible saved profiles before applying the optional fallback limit. */
internal fun selectSavedProfiles(
    profiles: List<com.jarvis.assistant.ModelProfile>,
    mode: AiMode,
    online: Boolean,
    fallbackEnabled: Boolean,
): List<com.jarvis.assistant.ModelProfile> {
    val localOnly = mode == AiMode.OFFLINE || !online
    // Skip cloud presets before AUTO selection when their saved credential is absent/unreadable.
    // Non-empty but rejected credentials remain governed by HTTP auth classification and the circuit breaker.
    val credentialReady = profiles.filter { profile ->
        val remoteCustomMissingKey = profile.providerId == "custom" &&
            !Endpoints.isLoopback(profile.baseUrl) && profile.apiKey.isBlank()
        !remoteCustomMissingKey && (!profile.preset.needsKey || profile.toConfig().apiKey.isNotBlank())
    }
    // Offline/no-network is strictly this-device loopback only; LAN-hosted Ollama/LM Studio
    // remain optional advanced presets for online use, never an offline substitute.
    val eligible = if (localOnly) credentialReady.filter { Endpoints.isLoopback(it.baseUrl) } else credentialReady
    if (mode == AiMode.AUTO && online && !fallbackEnabled) {
        // Keep all on-device profiles ahead of one explicitly configured primary cloud profile.
        // This preserves local-first operation even when fallback is otherwise disabled.
        val onDevice = eligible.filter { Endpoints.isLoopback(it.baseUrl) }
        val cloudPrimary = eligible.firstOrNull { !Endpoints.isLocal(it.baseUrl) }
        return onDevice + listOfNotNull(cloudPrimary)
    }
    return if (fallbackEnabled) eligible else eligible.take(1)
}


/** Local fallback preparation is independent of saved cloud profiles. */
internal fun shouldAttemptBuiltinDownload(hasModel: Boolean): Boolean = !hasModel


internal fun routingFailureMessage(hasProfiles: Boolean, hasMissingKey: Boolean, validatedInternet: Boolean, localAvailable: Boolean, offlineMode: Boolean): String = when {
    !hasProfiles -> "कोई AI मॉडल Save नहीं किया गया है—Models में जाकर Save दबाएं।"
    !offlineMode && !validatedInternet && !localAvailable -> "इंटरनेट उपलब्ध नहीं है (Unvalidated Network), इसलिए Cloud AI काम नहीं कर सकता।"
    hasMissingKey -> "Saved API Key पढ़ी नहीं जा सकी—कृपया Models में जाकर API Key दोबारा Save करें।"
    else -> "इस मोड में कोई उपलब्ध AI मॉडल नहीं है। Models और AI Mode की सेटिंग जाँचें।"
}
