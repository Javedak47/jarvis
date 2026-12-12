package com.jarvis.assistant.service

/**
 * Releases resources created by JarvisService, including when foreground-service startup failed.
 *
 * Cleanup is deliberately best-effort: one broken native/Android resource must not prevent the
 * remaining resources from being released.
 */
internal fun releaseServiceResources(
    releaseVoice: () -> Unit,
    cancelSpeech: () -> Unit,
    shutdownSpeaker: () -> Unit,
    onFailure: (resource: String, error: Throwable) -> Unit = { _, _ -> }
) {
    listOf(
        "voice input" to releaseVoice,
        "speech recognizer" to cancelSpeech,
        "speaker" to shutdownSpeaker
    ).forEach { (resource, cleanup) ->
        runCatching(cleanup).onFailure { error ->
            runCatching { onFailure(resource, error) }
        }
    }
}
