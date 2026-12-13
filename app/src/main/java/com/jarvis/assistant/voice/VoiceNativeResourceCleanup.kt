package com.jarvis.assistant.voice

/**
 * Releases every voice resource independently: one native cleanup failure must not leak the rest.
 * The failure reporter is also isolated because logging/diagnostics must never interrupt cleanup.
 */
internal fun releaseVoiceNativeResources(
    cancelCommand: () -> Unit,
    releaseSpotter: () -> Unit,
    releaseRecognizer: () -> Unit,
    onFailure: (resource: String, error: Throwable) -> Unit = { _, _ -> },
) {
    listOf(
        "command stream" to cancelCommand,
        "wake-word model" to releaseSpotter,
        "speech-recognition model" to releaseRecognizer,
    ).forEach { (resource, cleanup) ->
        runCatching(cleanup).onFailure { error ->
            runCatching { onFailure(resource, error) }
        }
    }
}
