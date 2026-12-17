package com.jarvis.assistant.ui

/** Actionable, credential-safe diagnostics for provider connection failures. */
internal object ProviderHttpErrorHints {
    fun describe(message: String?, provider: String, model: String): String {
        val raw = message.orEmpty()
        val lower = raw.lowercase()
        val status = Regex("""HTTP\s+(\d{3})""").find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull()
        return when {
            lower.contains("cleartext") || lower.contains("not permitted by network security") ->
                "Android blocked this unencrypted HTTP connection. Use HTTPS for LAN/remote servers. HTTP is supported only for localhost/127.0.0.1 without an API key."
            lower.contains("failed to connect") || lower.contains("no route to host") || lower.contains("network is unreachable") || lower.contains("unreachable") ->
                "Cannot reach the $provider server. For a LAN address (192.168.x.x/10.x.x.x), connect this phone and computer to the same Wi-Fi/LAN. Mobile data (4G/5G) usually cannot reach a private LAN address. Check the server, LAN binding and firewall."
            lower.contains("timeout") || lower.contains("timed out") ->
                "The $provider server did not respond in time. Check network reachability, server load and firewall, then retry."
            status == 401 -> "The $provider rejected authentication (HTTP 401). Re-enter a valid API key."
            status == 403 -> "The $provider denied access (HTTP 403). Check project permissions, model access and billing/quota."
            status == 404 -> "The $provider returned HTTP 404. Check the API base path/version and confirm model '$model' is available to this account."
            status == 429 -> "The $provider rate-limited this request (HTTP 429). Check quota/rate limits, wait briefly, then retry."
            status != null && status in 500..599 -> "The $provider server returned HTTP $status. Retry later and check provider status."
            lower.contains("unknownhost") || lower.contains("unable to resolve host") ->
                "Could not resolve the $provider host. Check the hostname, DNS and internet connection."
            else -> raw.take(240).ifBlank { "Connection test failed. Check the server address, API key and model ID." }
        }
    }
}
