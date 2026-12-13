package com.jarvis.assistant.ui

/**
 * Turns common provider HTTP failures into actionable setup guidance.
 * It never changes the configured model or retries with an unverified substitute.
 */
internal object ProviderHttpErrorHints {
    fun describe(message: String?, provider: String, model: String): String {
        val raw = message.orEmpty()
        val lower = raw.lowercase()
        val status = Regex("""HTTP\\s+(\\d{3})""").find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull()
        return when {
            status == 404 && (lower.contains("model_not_found") || lower.contains("model not found")) ->
                "Model '$model' is not available to this $provider API key/project, or the model ID is incorrect. Check the exact model ID and its access in the provider dashboard, then test again. Jarvis did not change your model automatically."
            status == 404 ->
                "The $provider endpoint returned HTTP 404. Check the provider endpoint/API version and model ID. Original error: ${raw.take(180)}"
            status == 401 ->
                "The $provider rejected the API key (HTTP 401). Check that the key is valid, active, and belongs to the selected provider."
            status == 403 ->
                "The $provider denied this request (HTTP 403). Check project permissions, model access, and billing/quota settings."
            else -> raw.take(300).ifBlank { "Connection test failed: ${message ?: "unknown error"}" }
        }
    }
}
