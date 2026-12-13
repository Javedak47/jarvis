package com.jarvis.assistant.router

import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneInternetSearchTest {
    @Test
    fun parsesTitlesSnippetsAndRedirectedSourceUrls() {
        val html = """
            <div class="result results_links">
              <a class="result__a" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fexample.com%2Farticle&amp;rut=abc">Example <b>Article</b></a>
              <a class="result__snippet">A useful &amp; safe summary.</a>
            </div>
            <div class="result results_links">
              <a class="result__a" href="https://news.example.org/story">News Story</a>
              <td class="result__snippet">Second source summary</td>
            </div>
        """.trimIndent()

        val results = PhoneInternetSearch.parseResults(html)

        assertEquals(2, results.size)
        assertEquals("Example Article", results[0].title)
        assertEquals("A useful & safe summary.", results[0].snippet)
        assertEquals("https://example.com/article", results[0].url)
        assertEquals("https://news.example.org/story", results[1].url)
    }

    @Test
    fun ignoresUnsafeOrSearchEngineRedirectLinks() {
        val html = """
            <a class="result__a" href="javascript:alert(1)">Unsafe</a>
            <a class="result__a" href="https://duckduckgo.com/about">Search engine</a>
            <a class="result__a" href="https://example.com/ok">Safe result</a>
        """.trimIndent()

        val results = PhoneInternetSearch.parseResults(html)

        assertEquals(1, results.size)
        assertEquals("https://example.com/ok", results.single().url)
    }

    @Test
    fun responseReaderAcceptsWithinLimitAndRejectsOversizeBody() {
        assertEquals("hello", PhoneInternetSearch.readUtf8Bounded(ByteArrayInputStream("hello".toByteArray()), 5))
        assertNull(PhoneInternetSearch.readUtf8Bounded(ByteArrayInputStream("hello".toByteArray()), 4))
    }

    @Test
    fun respectsResultLimitAndRejectsBlankInput() {
        val html = (1..4).joinToString("") { index ->
            """<a class="result__a" href="https://example.com/$index">Result $index</a>"""
        }

        assertEquals(2, PhoneInternetSearch.parseResults(html, limit = 2).size)
        assertTrue(PhoneInternetSearch.parseResults("  ").isEmpty())
        assertTrue(PhoneInternetSearch.parseResults(html, limit = 0).isEmpty())
    }
}
