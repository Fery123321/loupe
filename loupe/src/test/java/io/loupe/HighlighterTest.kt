package io.loupe

import io.loupe.internal.Highlighter
import io.loupe.internal.TokenType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HighlighterTest {

    private fun typed(text: String) = Highlighter.tokens(text).map { text.substring(it.start, it.end) to it.type }

    @Test
    fun `json keys, strings, numbers and literals are told apart`() {
        val json = """
            {
              "name": "Loupe \"lens\"",
              "count": -12.5e3,
              "ok": true,
              "gone": null,
              "items": [1, "a"]
            }
        """.trimIndent()
        val t = typed(json).filter { it.second != TokenType.PUNCTUATION }
        assertEquals(
            listOf(
                "\"name\"" to TokenType.KEY, "\"Loupe \\\"lens\\\"\"" to TokenType.STRING,
                "\"count\"" to TokenType.KEY, "-12.5e3" to TokenType.NUMBER,
                "\"ok\"" to TokenType.KEY, "true" to TokenType.LITERAL,
                "\"gone\"" to TokenType.KEY, "null" to TokenType.LITERAL,
                "\"items\"" to TokenType.KEY, "1" to TokenType.NUMBER, "\"a\"" to TokenType.STRING,
            ),
            t,
        )
    }

    @Test
    fun `broken or truncated json never throws and stays in bounds`() {
        listOf("{\"a\": \"unterminated", "[1, 2", "{\"k\\", "{").forEach { text ->
            Highlighter.tokens(text).forEach { assertTrue(it.start >= 0 && it.end <= text.length && it.start < it.end) }
        }
    }

    @Test
    fun `form bodies get keys and values`() {
        assertEquals(
            listOf("a" to TokenType.KEY, "=" to TokenType.PUNCTUATION, "1" to TokenType.STRING, "&" to TokenType.PUNCTUATION,
                "b" to TokenType.KEY, "=" to TokenType.PUNCTUATION, "two" to TokenType.STRING),
            typed("a=1&b=two"),
        )
    }

    @Test
    fun `plain text is left alone`() {
        assertTrue(Highlighter.tokens("<html><body>hi</body></html>").isEmpty())
        assertTrue(Highlighter.tokens("just some text").isEmpty())
    }
}
