package com.jarvis.assistant.router

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

/**
 * Small, API-key-free web retrieval using the phone's normal network connection.
 *
 * This is retrieval only: it does not invoke Gemini/OpenAI and does not claim that a result was AI-verified.
 * DuckDuckGo's public HTML endpoint may rate-limit or change markup; callers must handle an empty result safely.
 */
internal class PhoneInternetSearch(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .callTimeout(12, TimeUnit.SECONDS)
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build(),
    private val endpoint: String = "https://html.duckduckgo.com/html/",
) {
    data class Result(val title: String, val snippet: String, val url: String)

    fun search(query: String, limit: Int = 3): List<Result> {
        val cleanQuery = query.trim().take(240)
        if (cleanQuery.isEmpty()) return emptyList()
        val base = endpoint.toHttpUrl()
        val url = base.newBuilder().addQueryParameter("q", cleanQuery).build()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "JarvisAndroid/0.2 (web search)")
            .header("Accept", "text/html")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            val body = response.body ?: return emptyList()
            if ((body.contentLength() ?: 0L) > MAX_RESPONSE_BYTES) return emptyList()
            val html = body.string().take(MAX_RESPONSE_BYTES)
            return parseResults(html, limit)
        }
    }

    companion object {
        private const val MAX_RESPONSE_BYTES = 1_000_000

        /** Parses only ordinary result links/snippets; never executes or renders returned HTML. */
        internal fun parseResults(html: String, limit: Int = 3): List<Result> {
            if (limit <= 0 || html.isBlank()) return emptyList()
            val blocks = Regex(
                """(?is)<div[^>]*class=["'][^"']*result[^"']*["'][^>]*>(.*?)</div>\s*</div>"""
            ).findAll(html).map { it.groupValues[1] }.toList()
            val results = mutableListOf<Result>()
            for (block in blocks) {
                val link = Regex(
                    """(?is)<a[^>]*class=["'][^"']*result__a[^"']*["'][^>]*href=["']([^"']+)["'][^>]*>(.*?)</a>"""
                ).find(block) ?: continue
                val target = resolveResultUrl(link.groupValues[1]) ?: continue
                val title = cleanText(link.groupValues[2])
                if (title.isBlank()) continue
                val snippet = Regex(
                    """(?is)<a[^>]*class=["'][^"']*result__snippet[^"']*["'][^>]*>(.*?)</a>|<td[^>]*class=["'][^"']*result__snippet[^"']*["'][^>]*>(.*?)</td>"""
                ).find(block)?.let { cleanText(it.groupValues[1].ifBlank { it.groupValues[2] }) }.orEmpty()
                if (results.none { it.url == target }) results += Result(title, snippet, target)
                if (results.size >= limit.coerceAtMost(5)) break
            }
            return results
        }

        private fun resolveResultUrl(raw: String): String? {
            val decoded = raw.replace("&amp;", "&")
            val candidate = runCatching {
                val uri = java.net.URI(if (decoded.startsWith("//")) "https:$decoded" else decoded)
                val query = uri.rawQuery.orEmpty().split('&').mapNotNull { part ->
                    val pair = part.split('=', limit = 2)
                    if (pair.size == 2) pair[0] to pair[1] else null
                }.toMap()
                val redirect = query["uddg"]?.let { URLDecoder.decode(it, StandardCharsets.UTF_8.name()) }
                redirect ?: decoded
            }.getOrNull() ?: return null
            val uri = runCatching { java.net.URI(candidate) }.getOrNull() ?: return null
            val scheme = uri.scheme?.lowercase()
            if (scheme !in setOf("http", "https") || uri.host.isNullOrBlank()) return null
            if (uri.host.endsWith("duckduckgo.com")) return null
            return uri.toASCIIString()
        }

        private fun cleanText(raw: String): String = raw
            .replace(Regex("(?is)<script.*?</script>|<style.*?</style>"), " ")
            .replace(Regex("(?s)<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
