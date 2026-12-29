package io.loupe.internal

import org.json.JSONTokener
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal object Format {
    private val timeFmt = ThreadLocal.withInitial { SimpleDateFormat("HH:mm:ss.SSS", Locale.US) }
    private val dateTimeFmt = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US) }
    private val fileFmt = ThreadLocal.withInitial { SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US) }

    fun time(ms: Long): String = timeFmt.get()!!.format(Date(ms))
    fun dateTime(ms: Long): String = dateTimeFmt.get()!!.format(Date(ms))
    fun fileStamp(ms: Long = System.currentTimeMillis()): String = fileFmt.get()!!.format(Date(ms))

    fun bytes(n: Long): String = when {
        n < 1024 -> "$n B"
        n < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", n / 1024.0)
        else -> String.format(Locale.US, "%.1f MB", n / (1024.0 * 1024))
    }

    fun duration(ms: Long?): String = when {
        ms == null -> "…"
        ms < 1000 -> "$ms ms"
        else -> String.format(Locale.US, "%.2f s", ms / 1000.0)
    }

    /**
     * Pretty-prints JSON; returns the input unchanged when it is not JSON.
     * Only whitespace changes (and `\/` becomes `/`): printing a parsed JSONObject would turn 10.00 into 10 and round long ids,
     * and an inspector must show what the server really sent.
     */
    fun prettyJson(text: String): String {
        val t = text.trim()
        if (!t.startsWith("{") && !t.startsWith("[")) return text
        val valid = try {
            val tokener = JSONTokener(t)
            tokener.nextValue()
            tokener.nextClean() == 0.toChar() // nothing after the value, unlike "[ERROR] some text"
        } catch (_: Exception) {
            false
        }
        return if (valid) indentJson(t) else text
    }

    private fun indentJson(json: String): String = buildString(json.length + json.length / 2) {
        var depth = 0
        fun newLine() { append('\n'); repeat(depth) { append("  ") } }
        var i = 0
        while (i < json.length) {
            val c = json[i]
            when {
                c == '"' -> {
                    append(c)
                    i++
                    while (i < json.length && json[i] != '"') {
                        if (json[i] == '\\' && i + 1 < json.length) {
                            if (json[i + 1] != '/') append('\\')
                            i++
                        }
                        append(json[i])
                        i++
                    }
                    append('"')
                }
                c == '{' || c == '[' -> {
                    append(c)
                    val next = (i + 1 until json.length).firstOrNull { !json[it].isWhitespace() }
                    if (next != null && (json[next] == '}' || json[next] == ']')) {
                        append(json[next])
                        i = next
                    } else {
                        depth++
                        newLine()
                    }
                }
                c == '}' || c == ']' -> { depth = (depth - 1).coerceAtLeast(0); newLine(); append(c) }
                c == ',' -> { append(c); newLine() }
                c == ':' -> append(": ")
                !c.isWhitespace() -> append(c)
            }
            i++
        }
    }

    fun isTextContentType(contentType: String?): Boolean {
        if (contentType == null) return false
        val ct = contentType.lowercase()
        return ct.startsWith("text/") || "json" in ct || "xml" in ct || "javascript" in ct ||
            "x-www-form-urlencoded" in ct || "graphql" in ct || "html" in ct
    }

    /** cURL command that reproduces the request (redacted values stay redacted). */
    fun curl(t: HttpTransaction): String = buildString {
        append("curl -X ").append(t.method).append(" '").append(t.url.replace("'", "'\\''")).append('\'')
        t.requestHeaders.forEach { (k, v) -> append(" \\\n  -H '").append(k).append(": ").append(v.replace("'", "'\\''")).append('\'') }
        // OkHttp keeps the content type on the body, not in the headers; without it curl would send the body as a form.
        t.requestContentType?.takeIf { t.requestHeaders.none { (k, _) -> k.equals("Content-Type", ignoreCase = true) } }?.let {
            append(" \\\n  -H 'Content-Type: ").append(it.replace("'", "'\\''")).append('\'')
        }
        t.requestBody?.takeIf { it.isNotEmpty() && !it.startsWith("(") }?.let {
            append(" \\\n  --data-raw '").append(it.replace("'", "'\\''")).append('\'')
        }
    }

    /** Plain-text dump of one transaction, for sharing. */
    fun transactionText(t: HttpTransaction): String = buildString {
        appendLine("${t.method} ${t.url}")
        appendLine("Status: ${t.error ?: t.responseCode?.let { "$it ${t.responseMessage.orEmpty()}".trim() } ?: "pending"}")
        appendLine("Started: ${dateTime(t.startedAt)}   Duration: ${duration(t.durationMs)}")
        t.protocol?.let { appendLine("Protocol: $it${t.hostIp?.let { ip -> "   Host IP: $ip" }.orEmpty()}") }
        t.tlsVersion?.let { appendLine("TLS: $it${t.cipherSuite?.let { c -> "   Cipher suite: $c" }.orEmpty()}") }
        appendLine("Size: request ${bytes(t.requestSize)}, response ${bytes(t.responseSize)}, total ${bytes(t.totalSize)}")
        t.mockedBy?.let { appendLine("Mocked by Loupe rule: $it") }
        t.simulated?.let { appendLine("Simulated: $it") }
        appendLine()
        appendLine("---- Request headers ----")
        t.requestHeaders.forEach { (k, v) -> appendLine("$k: $v") }
        t.requestBody?.let { appendLine(); appendLine("---- Request body ----"); appendLine(readable(it)) }
        appendLine()
        appendLine("---- Response headers ----")
        t.responseHeaders.forEach { (k, v) -> appendLine("$k: $v") }
        t.responseBody?.let { appendLine(); appendLine("---- Response body ----"); appendLine(readable(it)) }
    }

    /** Pretty-printed when small; a large body is kept as captured, since re-formatting it costs far more than it helps. */
    private fun readable(body: String) = if (body.length <= PRETTY_MAX_CHARS) prettyJson(body) else body

    private const val PRETTY_MAX_CHARS = 64 * 1024
}

/** Removes secrets before anything is stored, shown or exported. The real request is not changed. */
internal class Redactor(headers: Set<String>, bodyKeys: Set<String>) {
    private val headerNames = headers.map { it.lowercase() }.toSet()
    // Header names are body keys too: many APIs echo headers or return tokens in JSON.
    private val allBodyKeys = (bodyKeys + headers).map { it.lowercase() }.toSet()
    // One pattern per body format, matching any of the keys: a single pass over a large body instead of one per key.
    // Strings may end at the end of the text: a truncated body can stop in the middle of a secret. The quantifiers are
    // possessive (*+) because backtracking over a long token overflows the stack.
    private val jsonPattern = anyKey(allBodyKeys) { keys ->
        "(\"(?:$keys)\"\\s*:\\s*)(\"[^\"\\\\]*+(?:\\\\.[^\"\\\\]*+)*+(?:\"|\\\\?$)|-?\\d+(?:\\.\\d+)?|true|false|null)"
    }
    // JSON embedded as a string inside JSON: {"data":"{\"password\":\"x\"}"}
    private val escapedJsonPattern = anyKey(allBodyKeys) { keys ->
        "(\\\\\"(?:$keys)\\\\\"\\s*:\\s*)(\\\\\"(?:[^\"]*?\\\\\"|[^\"]*+$)|-?\\d+(?:\\.\\d+)?|true|false|null)"
    }
    private val formPattern = anyKey(bodyKeys) { keys -> "(^|&)($keys)=([^&]*)" }
    // A URL inside a JSON or XML body: its value also ends with the string around it, or the rest of the body would go too.
    private val urlPattern = anyKey(bodyKeys) { keys -> "([?&])($keys)=([^&\"'<\\s\\\\]*)" }

    fun header(name: String, value: String): String = if (name.lowercase() in headerNames) MASK else value

    fun body(text: String): String {
        var out = text
        // Skip a pattern when the text cannot contain what it looks for.
        if ('"' in out) jsonPattern?.let { p -> out = p.replace(out) { m -> m.groupValues[1] + "\"$MASK\"" } }
        if ("\\\"" in out) escapedJsonPattern?.let { p -> out = p.replace(out) { m -> m.groupValues[1] + "\\\"$MASK\\\"" } }
        val isForm = out.trimStart().firstOrNull() !in listOf('{', '[', '"', '<')
        if ('=' in out) (if (isForm) formPattern else urlPattern)?.let { p -> out = p.replace(out) { m -> m.groupValues[1] + m.groupValues[2] + "=" + MASK } }
        return out
    }

    private fun anyKey(keys: Set<String>, pattern: (String) -> String): Regex? =
        if (keys.isEmpty()) null else Regex(pattern(keys.joinToString("|") { Regex.escape(it) }), RegexOption.IGNORE_CASE)

    companion object {
        const val MASK = "•••"
    }
}
