package io.loupe.internal

import android.util.Log
import io.loupe.LoupeLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.atomic.AtomicLong

private val ids = AtomicLong(0)
internal fun nextId(): Long = ids.incrementAndGet()

/** Thread-safe, bounded list exposed as a StateFlow (newest first). */
internal open class RingStore<T>(private val capacity: Int) {
    private val lock = Any()
    private val _items = MutableStateFlow<List<T>>(emptyList())
    val items: StateFlow<List<T>> = _items

    fun add(item: T) = synchronized(lock) {
        val list = _items.value
        // Copies the whole list in bulk, then drops the oldest: called for every log line, so it must stay cheap with a
        // full store. Not addAll(subList): before Android 10 that copies item by item, six times slower.
        val max = capacity.coerceAtLeast(1)
        _items.value = ArrayList<T>(list.size + 1).apply {
            add(item)
            addAll(list)
            while (size > max) removeAt(lastIndex)
        }
    }

    fun update(predicate: (T) -> Boolean, transform: (T) -> T) = synchronized(lock) {
        _items.value = _items.value.map { if (predicate(it)) transform(it) else it }
    }

    fun clear() = synchronized(lock) { _items.value = emptyList() }
}

// ------------------------------------------------------------------------------------ Logs

internal data class LogEntry(
    val id: Long,
    val time: Long,
    val level: LoupeLevel,
    val tag: String?,
    val message: String,
    val stackTrace: String?,
) {
    fun format(): String = buildString {
        append(Format.dateTime(time)).append(' ').append(level.letter).append('/')
        append(tag ?: "-").append(": ").append(message)
        if (stackTrace != null) append('\n').append(stackTrace)
    }
}

internal class LogStore(capacity: Int, private val timeline: TimelineStore) : RingStore<LogEntry>(capacity) {
    fun add(level: LoupeLevel, tag: String?, message: String, throwable: Throwable?) {
        add(LogEntry(nextId(), System.currentTimeMillis(), level, tag, message, throwable?.let { Log.getStackTraceString(it) }))
        if (level >= LoupeLevel.WARN) {
            timeline.add(TimelineEvent.Type.LOG, "${level.name.lowercase()}: ${tag?.let { "$it: " } ?: ""}${message.take(140)}")
        }
    }
}

// ------------------------------------------------------------------------------------ Timeline

internal data class TimelineEvent(val id: Long, val time: Long, val type: Type, val text: String) {
    enum class Type(val label: String) { SCREEN("Screen"), TAP("Tap"), NETWORK("Network"), LOG("Log"), EVENT("Event"), APP("App") }

    fun format(): String = "${Format.time(time)}  [${type.label}] $text"
}

internal class TimelineStore(capacity: Int) : RingStore<TimelineEvent>(capacity) {
    fun add(type: TimelineEvent.Type, text: String) = add(TimelineEvent(nextId(), System.currentTimeMillis(), type, text))
    fun custom(text: String) = add(TimelineEvent.Type.EVENT, text)

    /** Human readable steps (oldest first) for a bug report: screens, taps and custom events. */
    fun steps(limit: Int = 20): List<String> = items.value
        .filter { it.type == TimelineEvent.Type.SCREEN || it.type == TimelineEvent.Type.TAP || it.type == TimelineEvent.Type.EVENT }
        .take(limit)
        .reversed()
        .map { e ->
            when (e.type) {
                TimelineEvent.Type.SCREEN -> "Open ${e.text}"
                TimelineEvent.Type.TAP -> "Tap ${e.text}"
                else -> e.text
            }
        }
}

// ------------------------------------------------------------------------------------ Network

internal data class HttpTransaction(
    val id: Long,
    val startedAt: Long,
    val method: String,
    val url: String,
    val host: String,
    val path: String,
    val requestHeaders: List<Pair<String, String>> = emptyList(),
    val requestBody: String? = null,
    val requestContentType: String? = null,
    val requestSize: Long = 0,
    val responseCode: Int? = null,
    val responseMessage: String? = null,
    val protocol: String? = null,
    /** IP the call connected to; from the connection when known, else a DNS lookup of [host]. */
    val hostIp: String? = null,
    /** TLS version and cipher suite of the connection; both null for plain HTTP. */
    val tlsVersion: String? = null,
    val cipherSuite: String? = null,
    /** When the response headers arrived (OkHttp's receivedResponseAtMillis). */
    val receivedAt: Long? = null,
    val responseHeaders: List<Pair<String, String>> = emptyList(),
    val responseBody: String? = null,
    val responseContentType: String? = null,
    val responseSize: Long = 0,
    val responseImage: ByteArray? = null,
    val durationMs: Long? = null,
    val error: String? = null,
    val mockedBy: String? = null,
    val simulated: String? = null,
) {
    val isHttps get() = url.startsWith("https://", ignoreCase = true)
    val totalSize get() = requestSize + responseSize
    val isPending get() = responseCode == null && error == null
    val isFailed get() = error != null
    val isError get() = isFailed || (responseCode ?: 0) >= 400
    val statusText: String get() = when {
        error != null -> "ERR"
        responseCode == null -> "…"
        else -> responseCode.toString()
    }

    fun summary(): String = buildString {
        append(Format.time(startedAt)).append("  ").append(method).append(' ').append(url).append("  → ")
        append(error ?: responseCode?.toString() ?: "pending")
        durationMs?.let { append(" (").append(it).append(" ms)") }
        mockedBy?.let { append(" [mock: ").append(it).append(']') }
    }

    // ByteArray breaks data-class equality; ids are unique so compare by id + state.
    override fun equals(other: Any?) = other is HttpTransaction && other.id == id && other.responseCode == responseCode &&
        other.error == error && other.durationMs == durationMs && other.hostIp == hostIp
    override fun hashCode() = id.hashCode()
}

internal class NetworkStore(capacity: Int) : RingStore<HttpTransaction>(capacity) {
    fun find(id: Long) = items.value.firstOrNull { it.id == id }
}
