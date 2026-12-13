package io.loupe.internal

/** What a piece of a request or response body is, so the UI can colour it. */
internal enum class TokenType { KEY, STRING, NUMBER, LITERAL, PUNCTUATION }

internal data class Token(val start: Int, val end: Int, val type: TokenType)

/**
 * Splits a (pretty-printed) body into coloured tokens. Pure Kotlin, no Android, so it is unit-tested.
 *
 * - JSON: keys, string values, numbers, true/false/null and punctuation.
 * - Form bodies (`a=1&b=two`): keys and values.
 * - Anything else: no tokens (shown as plain text).
 *
 * It never throws and never needs valid input: a truncated or broken body is still coloured as far as it goes.
 */
internal object Highlighter {

    fun tokens(text: String): List<Token> {
        val t = text.trimStart()
        return when {
            t.startsWith("{") || t.startsWith("[") -> json(text)
            isForm(text) -> form(text)
            else -> emptyList()
        }
    }

    fun isForm(text: String): Boolean =
        text.isNotEmpty() && '=' in text && text.none { it == ' ' || it == '\n' || it == '{' || it == '<' }

    private fun json(text: String): List<Token> {
        val out = ArrayList<Token>()
        var i = 0
        val n = text.length
        while (i < n) {
            val c = text[i]
            when {
                c == '"' -> {
                    val start = i
                    i++
                    while (i < n && text[i] != '"') i += if (text[i] == '\\') 2 else 1
                    i = minOf(i + 1, n)
                    var j = i
                    while (j < n && text[j].isWhitespace()) j++
                    out += Token(start, i, if (j < n && text[j] == ':') TokenType.KEY else TokenType.STRING)
                }
                c == '-' || c.isDigit() -> {
                    val start = i
                    i++
                    while (i < n && (text[i].isDigit() || text[i] in ".eE+-")) i++
                    out += Token(start, i, TokenType.NUMBER)
                }
                c.isLetter() -> {
                    val start = i
                    while (i < n && text[i].isLetter()) i++
                    out += Token(start, i, TokenType.LITERAL)
                }
                c in "{}[],:" -> {
                    out += Token(i, i + 1, TokenType.PUNCTUATION)
                    i++
                }
                else -> i++
            }
        }
        return out
    }

    private fun form(text: String): List<Token> {
        val out = ArrayList<Token>()
        var pos = 0
        text.split('&').forEach { pair ->
            val eq = pair.indexOf('=')
            if (eq < 0) {
                out += Token(pos, pos + pair.length, TokenType.KEY)
            } else {
                out += Token(pos, pos + eq, TokenType.KEY)
                out += Token(pos + eq, pos + eq + 1, TokenType.PUNCTUATION)
                out += Token(pos + eq + 1, pos + pair.length, TokenType.STRING)
            }
            pos += pair.length
            if (pos < text.length) out += Token(pos, pos + 1, TokenType.PUNCTUATION)
            pos++
        }
        return out.filter { it.end > it.start }
    }
}
