package com.jarvis.assistant.runtime

import java.security.SecureRandom

/** Fixed settings for the on-device model server. Pure, so the command line can be unit-tested. */
object RuntimeConfig {
    const val MODEL_FILE = "qwen2.5-1.5b-instruct-q4_k_m.gguf"
    const val MODEL_NAME = "qwen2.5-1.5b-instruct"
    const val BINARY = "libllama_server.so"
    const val BUILTIN_PROFILE_ID = "builtin-on-device-qwen"

    // SHA-256 published by the canonical Qwen Hugging Face repository at immutable revision
    // dd26da440ef0330c47919d1ecae0966d24022222 for this exact GGUF file.
    const val MODEL_SHA256 = "6a1a2eb6d15622bf3c96857206351ba97e1af16c30d7a74ee38970e434e9407e"
    const val MODEL_URL = "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/dd26da440ef0330c47919d1ecae0966d24022222/qwen2.5-1.5b-instruct-q4_k_m.gguf"
    val MODEL_URLS = listOf(MODEL_URL)

    /** Four threads on an 8-core phone; constrain concurrency on low-memory devices. */
    fun threadsFor(cores: Int): Int = (cores / 2).coerceIn(2, 4)

    const val MIN_AVAILABLE_MEMORY_MB = 1400L

    /** Keep the KV cache small on constrained phones while retaining the existing 4K default. */
    fun contextForAvailableMemoryMb(availableMb: Long): Int = when {
        availableMb < 2200L -> 1024
        availableMb < 3500L -> 2048
        else -> 4096
    }

    fun threadsFor(cores: Int, availableMemoryMb: Long): Int =
        if (availableMemoryMb < 2200L) 2 else threadsFor(cores)

    /** Keep llama.cpp's prompt/cache allocation proportional to free memory. */
    fun cacheRamForAvailableMemoryMb(availableMb: Long): Int = when {
        availableMb < 2200L -> 128
        availableMb < 3500L -> 256
        availableMb < 5500L -> 384
        else -> 512
    }

    /** The listener is a filesystem socket inside the application's private directory. */
    fun args(
        model: String,
        socketPath: String,
        apiKey: String,
        threads: Int,
        context: Int = 4096,
        cacheRamMb: Int = 512,
    ): List<String> = listOf(
        "-m", model,
        "--host", socketPath,
        "-c", context.toString(),
        "-t", threads.toString(),
        "-np", "1",
        "--cache-ram", cacheRamMb.coerceIn(64, 512).toString(),
        "--api-key", apiKey,
        "--no-webui",
    )

    fun newApiKey(): String {
        val bytes = ByteArray(24).also { SecureRandom().nextBytes(it) }
        return bytes.joinToString("") { "%02x".format(it) }
    }
}

/** What the runtime supervisor should do after a periodic check. */
object RuntimePolicy {
    enum class Action { NONE, RESTART, KILL_HUNG, STOP_IDLE }

    fun next(processAlive: Boolean, failedHealthChecks: Int, idleMs: Long, keepWarmMs: Long): Action = when {
        !processAlive -> if (keepWarmMs > 0 && idleMs > keepWarmMs) Action.STOP_IDLE else Action.RESTART
        failedHealthChecks >= 3 -> Action.KILL_HUNG
        keepWarmMs > 0 && idleMs > keepWarmMs -> Action.STOP_IDLE
        else -> Action.NONE
    }

    /** 2 s, 4 s, 8 s ... at most a minute. */
    fun restartDelayMs(consecutiveCrashes: Int): Long = (2000L shl (consecutiveCrashes - 1).coerceIn(0, 5)).coerceAtMost(60_000L)

    /** After this many crashes in a row the runtime stays down and says why, instead of restarting forever. */
    fun giveUp(consecutiveCrashes: Int) = consecutiveCrashes >= 5
}
