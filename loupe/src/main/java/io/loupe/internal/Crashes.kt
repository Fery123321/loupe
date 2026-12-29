package io.loupe.internal

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

internal data class CrashReport(
    val file: File,
    val time: Long,
    val thread: String,
    val exception: String,
    val message: String,
    val stackTrace: String,
    val screen: String?,
    val logs: List<String>,
    val network: List<String>,
    val timeline: List<String>,
    val device: String,
) {
    val title get() = exception.substringAfterLast('.') + (message.takeIf { it.isNotBlank() }?.let { ": $it" } ?: "")

    fun asText(): String = buildString {
        appendLine("Crash at ${Format.dateTime(time)} on thread \"$thread\"")
        screen?.let { appendLine("Screen: $it") }
        appendLine()
        appendLine(stackTrace)
    }

    companion object {
        fun read(file: File): CrashReport? = runCatching {
            val o = JSONObject(file.readText())
            fun list(name: String) = o.optJSONArray(name)?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
            CrashReport(
                file, o.getLong("time"), o.optString("thread"), o.optString("exception"), o.optString("message"),
                o.optString("stackTrace"), o.optString("screen").ifBlank { null }, list("logs"), list("network"), list("timeline"),
                o.optString("device"),
            )
        }.getOrNull()
    }
}

/** Crash snapshots on disk (newest first). A snapshot holds everything needed for a bug report. */
internal class CrashStore(private val dir: File, private val prefs: SharedPreferences) {
    private val _items = MutableStateFlow<List<CrashReport>>(emptyList())
    val items: StateFlow<List<CrashReport>> = _items
    private val _unseen = MutableStateFlow(false)
    val unseenFlow: StateFlow<Boolean> = _unseen

    fun load() {
        val files = dir.listFiles { f -> f.name.endsWith(".json") }?.sortedByDescending { it.name } ?: emptyList()
        files.drop(MAX).forEach { it.delete() }
        _items.value = files.take(MAX).mapNotNull { CrashReport.read(it) }
        _unseen.value = unseen() != null
    }

    /** Crash from the previous session that QA has not looked at yet. */
    fun unseen(): CrashReport? {
        val name = prefs.getString(KEY_UNSEEN, null) ?: return null
        return _items.value.firstOrNull { it.file.name == name }
    }

    fun markSeen() {
        prefs.edit().remove(KEY_UNSEEN).apply()
        _unseen.value = false
    }

    fun delete(report: CrashReport) {
        report.file.delete()
        if (prefs.getString(KEY_UNSEEN, null) == report.file.name) markSeen()
        _items.value = _items.value.filter { it.file != report.file }
    }

    fun clear() {
        dir.listFiles()?.forEach { it.delete() }
        markSeen()
        _items.value = emptyList()
    }

    /** Called from the crashing thread: must be synchronous and must not throw. */
    fun write(core: LoupeCore, thread: Thread, error: Throwable) {
        dir.mkdirs()
        val now = System.currentTimeMillis()
        val file = File(dir, "crash-${Format.fileStamp(now)}-$now.json")
        val root = error.rootCause()
        val o = JSONObject()
            .put("time", now)
            .put("thread", thread.name)
            .put("exception", root.javaClass.name)
            .put("message", root.message ?: "")
            .put("stackTrace", error.stackTraceToString()) // not Log.getStackTraceString: it is empty for an UnknownHostException
            .put("screen", core.tracker.currentHost?.javaClass?.simpleName ?: "")
            .put("logs", JSONArray(core.logs.items.value.take(300).reversed().map { it.format() }))
            .put("network", JSONArray(core.networkStore.items.value.take(60).reversed().map { it.summary() }))
            .put("timeline", JSONArray(core.timeline.items.value.take(120).reversed().map { it.format() }))
            .put("device", runCatching { DeviceInfo.text(core.app) }.getOrDefault(""))
        file.writeText(o.toString())
        prefs.edit().putString(KEY_UNSEEN, file.name).commit()
    }

    private fun Throwable.rootCause(): Throwable {
        var t: Throwable = this
        while (t.cause != null && t.cause !== t) t = t.cause!!
        return t
    }

    companion object {
        private const val KEY_UNSEEN = "crash.unseen"
        private const val MAX = 20
    }
}

/** Saves a crash snapshot, then lets the previous handler (Crashlytics, the system dialog…) run as usual. */
internal object CrashHandler {
    fun install(core: LoupeCore) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                core.timeline.add(TimelineEvent.Type.APP, "CRASH: ${error.javaClass.simpleName}: ${error.message}")
                core.crashes.write(core, thread, error)
            } catch (_: Throwable) {
            }
            if (previous != null) previous.uncaughtException(thread, error)
            else {
                android.os.Process.killProcess(android.os.Process.myPid())
                kotlin.system.exitProcess(10)
            }
        }
    }
}
