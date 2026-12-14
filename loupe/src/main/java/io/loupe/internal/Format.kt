package io.loupe.internal

import org.json.JSONArray
import org.json.JSONObject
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

    /** Pretty-prints JSON; returns the input unchanged when it is not JSON. */
    fun prettyJson(text: String): String {
        val t = text.trim()
        return try {
            when {
                t.startsWith("{") -> JSONObject(t).toString(2)
                t.startsWith("[") -> JSONArray(t).toString(2)
                else -> text
            }.replace("\\/", "/")
        } catch (_: Exception) {
            text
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
        t.requestBody?.takeIf { it.isNotEmpty() && !it.startsWith("(") }?.let {
            append(" \\\n  --data-raw '").append(it.replace("'", "'\\''")).append('\'')
        }
    }

    /** Plain-text dump of one transaction, for sharing. */
    fun transactionText(t: HttpTransaction): String = buildString {
        appendLine("${t.method} ${t.url}")
        appendLine("Status: ${t.error ?: "${t.responseCode} ${t.responseMessage.orEmpty()}"}")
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
    private val jsonPattern = anyKey(allBodyKeys) { keys ->
        "(\"(?:$keys)\"\\s*:\\s*)(\"(?:[^\"\\\\]|\\\\.)*\"|-?\\d+(?:\\.\\d+)?|true|false|null)"
    }
    // JSON embedded as a string inside JSON: {"data":"{\"password\":\"x\"}"}
    private val escapedJsonPattern = anyKey(allBodyKeys) { keys ->
        "(\\\\\"(?:$keys)\\\\\"\\s*:\\s*)(\\\\\"[^\"]*?\\\\\"|-?\\d+(?:\\.\\d+)?|true|false|null)"
    }
    private val formPattern = anyKey(bodyKeys) { keys -> "(^|&)($keys)=([^&]*)" }

    fun header(name: String, value: String): String = if (name.lowercase() in headerNames) MASK else value

    fun body(text: String): String {
        var out = text
        // Skip a pattern when the text cannot contain what it looks for.
        if ('"' in out) jsonPattern?.let { p -> out = p.replace(out) { m -> m.groupValues[1] + "\"$MASK\"" } }
        if ("\\\"" in out) escapedJsonPattern?.let { p -> out = p.replace(out) { m -> m.groupValues[1] + "\\\"$MASK\\\"" } }
        if ('=' in out) formPattern?.let { p -> out = p.replace(out) { m -> m.groupValues[1] + m.groupValues[2] + "=" + MASK } }
        return out
    }

    private fun anyKey(keys: Set<String>, pattern: (String) -> String): Regex? =
        if (keys.isEmpty()) null else Regex(pattern(keys.joinToString("|") { Regex.escape(it) }), RegexOption.IGNORE_CASE)

    companion object {
        const val MASK = "•••"
    }
}
