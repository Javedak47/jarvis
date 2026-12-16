package com.jarvis.assistant.router

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.util.concurrent.TimeUnit

/**
 * Bounded text-only reader for public web pages.
 *
 * It never renders HTML or executes scripts. Private/local hosts are blocked, redirects are
 * revalidated, and response size, redirect count and request time are capped.
 */
internal class PhoneWebReader(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .callTimeout(15, TimeUnit.SECONDS)
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build(),
) {
    data class Page(val url: String, val title: String, val text: String)

    fun read(rawUrl: String): Page? {
        var url = rawUrl.trim().take(2048).toHttpUrlOrNullSafe() ?: return null
        repeat(MAX_REDIRECTS + 1) { hop ->
            val checkedAddresses = publicAddresses(url.host) ?: return null
            // Pin the exact DNS answers that were checked, preventing a second lookup from
            // resolving the same hostname to a private address between validation and connect.
            val validatedHost = url.host
            val pinnedClient = client.newBuilder()
                .dns(object : Dns {
                    override fun lookup(hostname: String): List<InetAddress> {
                        return if (hostname.equals(validatedHost, ignoreCase = true)) {
                            checkedAddresses
                        } else {
                            Dns.SYSTEM.lookup(hostname)
                        }
                    }
                })
                .build()
            val request = Request.Builder().url(url)
                .header("User-Agent", "JarvisAndroid/0.2 (text-only web reader)")
                .header("Accept", "text/html,text/plain;q=0.9")
                .get().build()
            pinnedClient.newCall(request).execute().use { response ->
                if (response.code in REDIRECT_CODES) {
                    if (hop == MAX_REDIRECTS) return null
                    val location = response.header("Location") ?: return null
                    url = url.resolve(location) ?: return null
                    return@repeat
                }
                if (!response.isSuccessful) return null
                val type = response.header("Content-Type").orEmpty().lowercase()
                if (!type.contains("text/html") && !type.contains("text/plain")) return null
                val body = response.body ?: return null
                if (body.contentLength() > MAX_BYTES) return null
                val bytes = body.byteStream().use { input ->
                    val out = ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > MAX_BYTES) return null
                        out.write(buffer, 0, count)
                    }
                    out.toByteArray()
                }
                val raw = bytes.toString(Charsets.UTF_8)
                val title = TITLE.find(raw)?.groupValues?.get(1)?.let(::htmlToText).orEmpty().take(180)
                val text = if (type.contains("text/html")) htmlToText(raw) else raw
                if (text.isBlank()) return null
                return Page(url.toString(), title, text.take(MAX_TEXT_CHARS))
            }
        }
        return null
    }

    companion object {
        private const val MAX_BYTES = 1_000_000
        private const val MAX_REDIRECTS = 3
        private const val MAX_TEXT_CHARS = 8_000
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
        private val TITLE = Regex("(?is)<title[^>]*>(.*?)</title>")

        private fun String.toHttpUrlOrNullSafe(): HttpUrl? =
            runCatching { toHttpUrlOrNull() }.getOrNull()
                ?.takeIf { it.scheme == "http" || it.scheme == "https" }

        /** Resolve every address and reject private, loopback, link-local and special-use hosts. */
        internal fun isPublicHost(host: String): Boolean = publicAddresses(host) != null

        private fun publicAddresses(host: String): List<InetAddress>? {
            val normalized = host.trimEnd('.').lowercase()
            if (normalized.isBlank() || normalized == "localhost" ||
                normalized.endsWith(".localhost") || normalized.endsWith(".local") ||
                normalized.endsWith(".internal")
            ) return null
            val addresses = runCatching { InetAddress.getAllByName(normalized).toList() }.getOrNull() ?: return null
            if (addresses.isEmpty()) return null
            val allPublic = addresses.all { address ->
                val bytes = address.address.map { it.toInt() and 0xff }
                val ipv4 = bytes.size == 4
                val specialV4 = ipv4 && (
                    bytes[0] == 0 || bytes[0] == 10 || bytes[0] == 127 ||
                    bytes[0] >= 224 || (bytes[0] == 169 && bytes[1] == 254) ||
                    (bytes[0] == 172 && bytes[1] in 16..31) ||
                    (bytes[0] == 192 && bytes[1] == 168) ||
                    (bytes[0] == 100 && bytes[1] in 64..127) ||
                    (bytes[0] == 192 && bytes[1] == 0 && bytes[2] == 0) ||
                    (bytes[0] == 198 && bytes[1] in 18..19)
                )
                val specialV6 = bytes.size == 16 && (
                    address.isAnyLocalAddress || address.isLoopbackAddress ||
                    address.isLinkLocalAddress || address.isSiteLocalAddress ||
                    (bytes[0] and 0xfe) == 0xfc
                )
                !address.isAnyLocalAddress && !address.isLoopbackAddress &&
                    !address.isLinkLocalAddress && !address.isSiteLocalAddress &&
                    !address.isMulticastAddress && !specialV4 && !specialV6
            }
            return addresses.takeIf { allPublic }
        }

        /** Extract readable text only; scripts, styles and markup are never executed or rendered. */
        internal fun htmlToText(html: String): String = html
            .replace(Regex("(?is)<(script|style|noscript|svg|iframe)[^>]*>.*?</\\1>"), " ")
            .replace(Regex("(?is)<!--.*?-->"), " ")
            .replace(Regex("(?i)</(p|div|br|li|h[1-6]|tr|section|article)>"), "\\n")
            .replace(Regex("(?s)<[^>]+>"), " ")
            .replace("&nbsp;", " ").replace("&#160;", " ")
            .replace("&amp;", "&").replace("&quot;", "\"")
            .replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">")
            .replace(Regex("[ \\t\\x0B\\f\\r]+"), " ")
            .replace(Regex(" *\\n *"), "\\n")
            .replace(Regex("\\n{3,}"), "\\n\\n")
            .trim()
    }
}
