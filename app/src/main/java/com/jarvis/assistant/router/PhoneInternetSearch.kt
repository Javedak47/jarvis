package com.jarvis.assistant.router

import okhttp3.HttpUrl.Companion.toHttpUrl
import java.io.ByteArrayOutputStream
import java.io.InputStream
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

/**
 * API-key-free web retrieval through the phone's normal internet connection.
 * Retrieval only: no Gemini/OpenAI call and no claim that results are AI-verified.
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
        val url = endpoint.toHttpUrl().newBuilder().addQueryParameter("q", cleanQuery).build()
        val request = Request.Builder().url(url)
            .header("User-Agent", "JarvisAndroid/0.2 (web search)")
            .header("Accept", "text/html")
            .get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            val body = response.body ?: return emptyList()
            if ((body.contentLength() ?: 0L) > MAX_RESPONSE_BYTES) return emptyList()
            val html = body.byteStream().use { input ->
                readUtf8Bounded(input, MAX_RESPONSE_BYTES) ?: return emptyList()
            }
            return parseResults(html, limit)
        }
    }

    companion object {
        private const val MAX_RESPONSE_BYTES = 1_000_000

        /** Reads at most [maxBytes] plus one overflow byte; null means the response exceeded the cap. */
        internal fun readUtf8Bounded(input: InputStream, maxBytes: Int): String? {
            if (maxBytes < 0) return null
            val output = ByteArrayOutputStream(minOf(maxBytes, 8192))
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (total + count > maxBytes) return null
                output.write(buffer, 0, count)
                total += count
            }
            return output.toString(StandardCharsets.UTF_8.name())
        }

        /** Parses text and HTTP(S) links only; returned HTML is never rendered or executed. */
        internal fun parseResults(html: String, limit: Int = 3): List<Result> {
            if (limit <= 0 || html.isBlank()) return emptyList()
            val links = Regex(
                """(?is)<a[^>]*class=["'][^"']*result__a[^"']*["'][^>]*href=["']([^"']+)["'][^>]*>(.*?)</a>"""
            ).findAll(html).toList()
            val results = mutableListOf<Result>()
            links.forEachIndexed { index, link ->
                if (results.size >= limit.coerceIn(1, 5)) return@forEachIndexed
                val target = resolveResultUrl(link.groupValues[1]) ?: return@forEachIndexed
                val title = cleanText(link.groupValues[2])
                if (title.isBlank()) return@forEachIndexed
                val end = links.getOrNull(index + 1)?.range?.first ?: minOf(html.length, link.range.last + 2500)
                val section = html.substring(link.range.last + 1, end)
                val snippetMatch = Regex(
                    """(?is)(?:<a|<td)[^>]*class=["'][^"']*result__snippet[^"']*["'][^>]*>(.*?)</(?:a|td)>"""
                ).find(section)
                val snippet = snippetMatch?.groupValues?.get(1)?.let(::cleanText).orEmpty()
                if (results.none { it.url == target }) results += Result(title, snippet, target)
            }
            return results
        }

        private fun resolveResultUrl(raw: String): String? {
            val decoded = raw.replace("&amp;", "&")
            val candidate = runCatching {
                val uri = java.net.URI(if (decoded.startsWith("//")) "https:$decoded" else decoded)
                val redirect = uri.rawQuery.orEmpty().split('&').firstNotNullOfOrNull { part ->
                    val pair = part.split('=', limit = 2)
                    if (pair.size == 2 && pair[0] == "uddg") {
                        URLDecoder.decode(pair[1], StandardCharsets.UTF_8.name())
                    } else null
                }
                redirect ?: decoded
            }.getOrNull() ?: return null
            val uri = runCatching { java.net.URI(candidate) }.getOrNull() ?: return null
            if (uri.scheme?.lowercase() !in setOf("http", "https") || uri.host.isNullOrBlank()) return null
            if (uri.host.endsWith("duckduckgo.com")) return null
            return uri.toASCIIString()
        }

        private fun cleanText(raw: String): String = raw
            .replace(Regex("(?is)<script.*?</script>|<style.*?</style>"), " ")
            .replace(Regex("(?s)<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace("&#x27;", "'")
            .replace("&#39;", "'")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
