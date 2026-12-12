package io.loupe.internal

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal enum class Severity { Blocker, Critical, Major, Minor, Trivial }

/** What QA filled in on the Bug report screen. */
internal data class BugReportDraft(
    val title: String = "",
    val description: String = "",
    val steps: String = "",
    val expected: String = "",
    val actual: String = "",
    val severity: Severity = Severity.Major,
    val attachments: List<File> = emptyList(),
    val includeDevice: Boolean = true,
    val includeTimeline: Boolean = true,
    val includeLogs: Boolean = true,
    val includeNetwork: Boolean = true,
    val includeLogcat: Boolean = true,
    val crash: CrashReport? = null,
)

/** Builds the shareable report: Markdown text (paste into Jira/GitHub/Slack) and a ZIP with all evidence. */
internal object BugReportBuilder {

    fun markdown(core: LoupeCore, d: BugReportDraft): String = buildString {
        val info = DeviceInfo.sections(core.app)
        val app = info.first { it.title == "App" }.rows.toMap()
        val dev = info.first { it.title == "Device" }.rows.toMap()
        appendLine("# ${d.title.ifBlank { "Untitled bug" }}")
        appendLine()
        appendLine("**Severity:** ${d.severity}  ")
        appendLine("**App:** ${app["Name"]} ${app["Version"]}  ")
        appendLine("**Device:** ${dev["Model"]}, Android ${dev["Android"]}  ")
        appendLine("**Reported:** ${Format.dateTime(System.currentTimeMillis())}")
        if (d.description.isNotBlank()) { appendLine(); appendLine("## Description"); appendLine(d.description.trim()) }
        if (d.steps.isNotBlank()) { appendLine(); appendLine("## Steps to reproduce"); appendLine(d.steps.trim()) }
        if (d.expected.isNotBlank()) { appendLine(); appendLine("## Expected result"); appendLine(d.expected.trim()) }
        if (d.actual.isNotBlank()) { appendLine(); appendLine("## Actual result"); appendLine(d.actual.trim()) }
        d.crash?.let { c ->
            appendLine(); appendLine("## Crash")
            appendLine("`${c.title}` at ${Format.dateTime(c.time)}")
            appendLine("```"); appendLine(c.stackTrace.lines().take(25).joinToString("\n")); appendLine("```")
        }
        val failed = core.networkStore.items.value.filter { it.isError }.take(10)
        if (d.includeNetwork && failed.isNotEmpty()) {
            appendLine(); appendLine("## Failed requests")
            failed.forEach { appendLine("- `${it.method} ${it.url}` → ${it.error ?: it.responseCode}") }
        }
        val errors = core.logs.items.value.filter { it.level >= io.loupe.LoupeLevel.ERROR }.take(10)
        if (d.includeLogs && errors.isNotEmpty()) {
            appendLine(); appendLine("## Error logs")
            errors.forEach { appendLine("- ${Format.time(it.time)} ${it.tag ?: ""} ${it.message.take(200)}") }
        }
        val simulator = core.simulator.state.value
        if (simulator.isActive) { appendLine(); appendLine("> ⚠ Loupe network simulator was active: ${simulator.describe()}") }
        appendLine()
        appendLine("_Attachments: ${attachmentNames(d).joinToString()}_")
    }

    private fun attachmentNames(d: BugReportDraft) = buildList {
        add("report.md")
        if (d.includeDevice) add("device.txt")
        if (d.includeTimeline) add("timeline.txt")
        if (d.includeLogs) add("logs.txt")
        if (d.includeNetwork) { add("network.har"); add("network.txt") }
        if (d.includeLogcat) add("logcat.txt")
        if (d.crash != null) add("crash.txt")
        d.attachments.forEach { add(it.name) }
    }

    /** Must run off the main thread (logcat and file IO). */
    fun zip(core: LoupeCore, d: BugReportDraft): File {
        val dir = File(core.app.cacheDir, "loupe/reports").apply { mkdirs() }
        dir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 24 * 3600_000L }?.forEach { it.delete() }
        val slug = d.title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(40).ifBlank { "bug" }
        val out = File(dir, "bugreport-${Format.fileStamp()}-$slug.zip")
        ZipOutputStream(out.outputStream().buffered()).use { zip ->
            fun text(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name)); zip.write(content.toByteArray()); zip.closeEntry()
            }
            text("report.md", markdown(core, d))
            if (d.includeDevice) text("device.txt", DeviceInfo.text(core.app) + panelText())
            if (d.includeTimeline) text("timeline.txt", core.timeline.items.value.reversed().joinToString("\n") { it.format() })
            if (d.includeLogs) text("logs.txt", core.logs.items.value.reversed().joinToString("\n") { it.format() })
            if (d.includeNetwork) {
                text("network.har", har(core.app, core.networkStore.items.value.reversed()).toString(2))
                text("network.txt", core.networkStore.items.value.reversed().joinToString("\n\n" + "=".repeat(60) + "\n\n") { Format.transactionText(it) })
            }
            if (d.includeLogcat) text("logcat.txt", Tools.logcat())
            d.crash?.let { c ->
                text("crash.txt", c.asText() + "\n\n--- Logs before the crash ---\n" + c.logs.joinToString("\n") +
                    "\n\n--- Network before the crash ---\n" + c.network.joinToString("\n") +
                    "\n\n--- Timeline before the crash ---\n" + c.timeline.joinToString("\n"))
            }
            d.attachments.filter { it.exists() }.forEach { f ->
                zip.putNextEntry(ZipEntry("attachments/${f.name}"))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        core.timeline.add(TimelineEvent.Type.APP, "Bug report created: ${d.title}")
        return out
    }

    private fun panelText(): String {
        val items = PanelRegistry.items.value.filter { it.key != null }
        if (items.isEmpty()) return ""
        return "\n\n## Developer panel values\n" + items.joinToString("\n") { item ->
            val v = when (item) {
                is PanelItem.Toggle -> item.value.value.toString()
                is PanelItem.Choice -> item.value.value
                is PanelItem.Text -> item.value.value
                is PanelItem.Slider -> listOf(item.value.value.toString(), item.unit).filter { it.isNotBlank() }.joinToString(" ")
                else -> ""
            }
            "${item.section} › ${item.title}: $v"
        }
    }

    /** HTTP Archive 1.2 — opens in Chrome DevTools, Charles, Proxyman, Postman… */
    fun har(context: Context, transactions: List<HttpTransaction>): JSONObject {
        fun headers(list: List<Pair<String, String>>) = JSONArray().apply { list.forEach { (k, v) -> put(JSONObject().put("name", k).put("value", v)) } }
        val entries = JSONArray()
        transactions.forEach { t ->
            val query = JSONArray()
            runCatching { android.net.Uri.parse(t.url) }.getOrNull()?.let { uri ->
                uri.queryParameterNames.forEach { n -> query.put(JSONObject().put("name", n).put("value", uri.getQueryParameter(n) ?: "")) }
            }
            val request = JSONObject()
                .put("method", t.method).put("url", t.url).put("httpVersion", t.protocol ?: "HTTP/1.1")
                .put("cookies", JSONArray()).put("headers", headers(t.requestHeaders)).put("queryString", query)
                .put("headersSize", -1).put("bodySize", t.requestSize)
            t.requestBody?.let { request.put("postData", JSONObject().put("mimeType", t.requestContentType ?: "").put("text", it)) }
            val response = JSONObject()
                .put("status", t.responseCode ?: 0).put("statusText", t.error ?: t.responseMessage ?: "")
                .put("httpVersion", t.protocol ?: "HTTP/1.1").put("cookies", JSONArray()).put("headers", headers(t.responseHeaders))
                .put("content", JSONObject().put("size", t.responseSize).put("mimeType", t.responseContentType ?: "").put("text", t.responseBody ?: ""))
                .put("redirectURL", "").put("headersSize", -1).put("bodySize", t.responseSize)
            val time = t.durationMs ?: 0
            entries.put(
                JSONObject()
                    .put("startedDateTime", iso(t.startedAt)).put("time", time)
                    .put("request", request).put("response", response).put("cache", JSONObject())
                    .put("timings", JSONObject().put("send", 0).put("wait", time).put("receive", 0))
                    .apply { t.mockedBy?.let { put("comment", "Mocked by Loupe rule: $it") } },
            )
        }
        return JSONObject().put(
            "log", JSONObject()
                .put("version", "1.2")
                .put("creator", JSONObject().put("name", "Loupe").put("version", "1.0.0"))
                .put("pages", JSONArray())
                .put("entries", entries)
                .put("comment", context.packageName),
        )
    }

    private fun iso(ms: Long): String =
        java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", java.util.Locale.US).format(java.util.Date(ms))
}
