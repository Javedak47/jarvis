package com.jarvis.assistant.ui

/**
 * Turns provider and network failures into actionable setup guidance.
 * Diagnostics never change the configured model or expose response bodies/API keys.
 */
internal object ProviderHttpErrorHints {
    fun describe(message: String?, provider: String, model: String): String {
        val raw = message.orEmpty()
        val lower = raw.lowercase()
        val status = Regex("""HTTP\\s+(\\d{3})""").find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull()
        return when {
            lower.contains("cleartext") || lower.contains("not permitted by network security") ->
                "Android blocked this unencrypted HTTP connection. Use HTTPS for LAN/remote servers. HTTP is supported only for localhost/127.0.0.1 without an API key."
            lower.contains("failed to connect") || lower.contains("no route to host") || lower.contains("network is unreachable") || lower.contains("unreachable") ->
                "Cannot reach the $provider server. For a LAN address (192.168.x.x/10.x.x.x), connect this phone and computer to the same Wi-Fi/LAN. Mobile data (4G/5G) usually cannot reach a private LAN address. Check the server, LAN binding and firewall."
            lower.contains("timeout") || lower.contains("timed out") ->
                "The connection to $provider timed out. Check your internet connection, network reachability and provider availability, then retry."
            status == 404 && lower.contains("deprecated") ->
                "The configured $provider model '$model' is deprecated. Select a currently supported model ID that is available to your API project, then test the connection again. Jarvis did not switch models or change your settings automatically."
            status == 404 && (lower.contains("model_not_found") || lower.contains("model not found")) ->
                "Model '$model' is not available to this $provider API key/project, or the model ID is incorrect. Check the exact model ID and its access in the provider dashboard, then test again. Jarvis did not change your model automatically."
            status == 404 ->
                "The $provider endpoint returned HTTP 404. Check the provider endpoint/API version and model ID. Jarvis did not change your settings automatically."
            status == 401 ->
                "The $provider rejected the API key (HTTP 401). Check that the key is valid, active, and belongs to the selected provider."
            status == 403 ->
                "The $provider denied this request (HTTP 403). Check project permissions, model access, and billing/quota settings."
            status == 429 ->
                "The $provider rate-limited this request (HTTP 429). Check your usage limits and quota, wait briefly, then test again."
            status != null && status in 500..599 ->
                "The $provider service returned HTTP $status. This is usually a provider-side outage; wait briefly and retry. Jarvis did not change your settings."
            lower.contains("unknownhost") || lower.contains("unable to resolve host") ->
                "Could not resolve the $provider host. Check the hostname, DNS and internet connection."
            else -> raw.take(240).ifBlank { "Connection test failed. Check the server address, API key and model ID." }
        }
    }
}
