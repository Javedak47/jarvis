package com.jarvis.assistant.ui

/**
 * Turns common provider HTTP failures into actionable setup guidance.
 * It never changes the configured model or retries with an unverified substitute.
 */
internal object ProviderHttpErrorHints {
    fun describe(message: String?, provider: String, model: String): String {
        val raw = message.orEmpty()
        val lower = raw.lowercase()
        val status = Regex("""HTTP\s+(\d{3})""").find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull()
        return when {
            status == 404 && lower.contains("deprecated") ->
                "The configured $provider model '$model' is deprecated. Select a currently supported model ID that is available to your API project, then test the connection again. Jarvis did not switch models or change your settings automatically."
            status == 404 && (lower.contains("model_not_found") || lower.contains("model not found")) ->
                "Model '$model' is not available to this $provider API key/project, or the model ID is incorrect. Check the exact model ID and its access in the provider dashboard, then test again. Jarvis did not change your model automatically."
            status == 404 ->
                "The $provider endpoint returned HTTP 404. Check the provider endpoint/API version and model ID. Original error: ${raw.take(180)}"
            status == 401 ->
                "The $provider rejected the API key (HTTP 401). Check that the key is valid, active, and belongs to the selected provider."
            status == 403 ->
                "The $provider denied this request (HTTP 403). Check project permissions, model access, and billing/quota settings."
            status == 429 ->
                "The $provider rate-limited this request (HTTP 429). Check your usage limits and quota, wait briefly, then test again."
            status != null && status in 500..599 ->
                "The $provider service returned HTTP $status. This is usually a provider-side outage; wait briefly and retry. Jarvis did not change your settings."
            lower.contains("timeout") || lower.contains("timed out") ->
                "The connection to $provider timed out. Check your internet connection and provider availability, then retry."
            else -> raw.take(300).ifBlank { "Connection test failed: ${message ?: "unknown error"}" }
        }
    }
}
