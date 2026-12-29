package io.loupe.internal

import okhttp3.Headers
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.Sink
import okio.Timeout
import okio.buffer
import java.io.IOException
import java.io.InterruptedIOException
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.zip.GZIPInputStream
import kotlin.random.Random

/**
 * Records OkHttp calls and applies the [Simulator]. Kept separate from [io.loupe.LoupeInterceptor]
 * so the store and simulator can be unit-tested without an installed Loupe.
 */
internal class NetworkRecorder(
    private val store: NetworkStore,
    private val simulator: Simulator,
    private val redactor: Redactor,
    private val maxBodyBytes: Long,
    private val timeline: TimelineStore?,
    private val random: Random = Random.Default,
    /** Finds the host's IP when the connection is not visible (application interceptors). Off the calling thread. */
    private val ipLookup: (String) -> String? = { host -> InetAddress.getByName(host).hostAddress },
    private val lookupExecutor: Executor = LOOKUP_EXECUTOR,
) {

    fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val start = System.currentTimeMillis()
        val tx = newTransaction(request, start)
        store.add(tx)

        val sim = simulator.state.value
        val rule = sim.rule(request.method, request.url.toString())
        val simulatedNotes = mutableListOf<String>()
        try {
            if (sim.offline) {
                simulatedNotes += "offline"
                throw UnknownHostException("Loupe offline mode: unable to resolve host \"${request.url.host}\"")
            }
            val delay = sim.delayMs + (rule?.delayMs ?: 0)
            if (delay > 0) {
                simulatedNotes += "+$delay ms delay"
                try {
                    Thread.sleep(delay.toLong())
                } catch (_: InterruptedException) {
                    // OkHttp and its callers only expect IOException from a call.
                    Thread.currentThread().interrupt()
                    throw InterruptedIOException("interrupted")
                }
            }
            if (sim.failureRate > 0 && random.nextInt(100) < sim.failureRate) {
                simulatedNotes += "random failure (${sim.failureRate}%)"
                throw IOException("Loupe simulated network failure")
            }
            val response = if (rule != null) mockResponse(request, rule) else chain.proceed(request)
            val connectedIp = chain.connection()?.route()?.socketAddress?.address?.hostAddress
            complete(tx.id, response, start, rule?.name, simulatedNotes, connectedIp)
            if (connectedIp == null && rule == null) lookUpIp(tx.id, request.url.host)
            return response
        } catch (e: Exception) {
            fail(tx.id, e, start, simulatedNotes)
            throw e
        }
    }

    private fun newTransaction(request: Request, start: Long): HttpTransaction {
        val body = request.body
        var size = 0L
        val text: String? = when {
            body == null -> null
            body.isDuplex() || body.isOneShot() -> "(streaming body not captured)"
            else -> try {
                val head = BodyHead(maxBodyBytes, body.contentLength())
                head.read(body)
                size = head.size
                bodyText(head.kept, body.contentType()?.toString(), size)
            } catch (e: Exception) {
                "(body could not be read: ${e.message})"
            }
        }
        val url = request.url
        return HttpTransaction(
            id = nextId(),
            startedAt = start,
            method = request.method,
            url = url.toString(),
            host = url.host,
            path = url.encodedPath + (url.encodedQuery?.let { "?$it" } ?: ""),
            requestHeaders = headers(request.headers),
            requestBody = text,
            requestContentType = body?.contentType()?.toString(),
            requestSize = size,
        )
    }

    private fun lookUpIp(id: Long, host: String) = lookupExecutor.execute {
        val ip = runCatching { ipLookup(host) }.getOrNull() ?: return@execute
        store.update({ it.id == id && it.hostIp == null }) { it.copy(hostIp = ip) }
    }

    private fun complete(
        id: Long,
        response: Response,
        start: Long,
        mockedBy: String?,
        simulated: List<String>,
        hostIp: String?,
    ) {
        val duration = System.currentTimeMillis() - start
        val contentType = response.header("Content-Type")
        var image: ByteArray? = null
        var size = 0L
        // Peeking waits for the body to end: an event stream never does, and the app would get nothing.
        val text: String? = if (contentType?.startsWith("text/event-stream", ignoreCase = true) == true) "(event stream not captured)" else try {
            // One byte more than the limit tells a cut-off body from one that just fits.
            val peeked = response.peekBody(maxBodyBytes.coerceAtMost(Long.MAX_VALUE - 1) + 1).bytes()
            val truncated = peeked.size > maxBodyBytes
            val bytes = if (truncated) peeked.copyOf(maxBodyBytes.toInt()) else peeked
            size = response.body.contentLength().takeIf { it >= 0 } ?: bytes.size.toLong()
            val gzipped = response.header("Content-Encoding").equals("gzip", ignoreCase = true)
            val raw = if (gzipped) gunzip(bytes) else bytes
            if (contentType?.startsWith("image/") == true) {
                image = raw
                "(image ${Format.bytes(raw.size.toLong())})"
            } else {
                val buffer = Buffer().write(raw)
                if (raw.isEmpty()) null else bodyText(buffer, contentType, if (truncated) maxOf(size, maxBodyBytes + 1) else buffer.size)
            }
        } catch (e: Exception) {
            "(body could not be read: ${e.message})"
        }
        store.update({ it.id == id }) {
            it.copy(
                responseCode = response.code,
                responseMessage = response.message,
                // A mock never touches the network, so there is no protocol, IP or TLS to report.
                protocol = if (mockedBy == null) response.protocol.toString() else null,
                hostIp = hostIp,
                tlsVersion = response.handshake?.tlsVersion?.javaName,
                cipherSuite = response.handshake?.cipherSuite?.javaName,
                receivedAt = response.receivedResponseAtMillis.takeIf { r -> r > 0 } ?: System.currentTimeMillis(),
                responseHeaders = headers(response.headers),
                responseBody = text,
                responseContentType = contentType,
                responseSize = size,
                responseImage = image,
                durationMs = duration,
                mockedBy = mockedBy,
                simulated = simulated.takeIf { s -> s.isNotEmpty() }?.joinToString(", "),
            )
        }
        val path = response.request.url.encodedPath
        timeline?.add(
            TimelineEvent.Type.NETWORK,
            "${response.request.method} $path → ${response.code} (${duration} ms)${if (mockedBy != null) " [mock]" else ""}",
        )
    }

    private fun fail(id: Long, e: Exception, start: Long, simulated: List<String>) {
        val duration = System.currentTimeMillis() - start
        val message = "${e.javaClass.simpleName}: ${e.message}"
        var tx: HttpTransaction? = null
        store.update({ it.id == id }) {
            it.copy(
                error = message, durationMs = duration,
                simulated = simulated.takeIf { s -> s.isNotEmpty() }?.joinToString(", "),
            ).also { t -> tx = t }
        }
        tx?.let { timeline?.add(TimelineEvent.Type.NETWORK, "${it.method} ${it.path.substringBefore('?')} ✕ ${e.javaClass.simpleName}") }
    }

    private fun mockResponse(request: Request, rule: MockRule): Response =
        Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(rule.code)
            .message("Loupe mock")
            .header("Content-Type", rule.contentType)
            .header("X-Loupe-Mock", rule.name)
            .body(rule.body.toResponseBody(rule.contentType.toMediaTypeOrNull()))
            .sentRequestAtMillis(System.currentTimeMillis())
            .receivedResponseAtMillis(System.currentTimeMillis())
            .build()

    private fun headers(h: Headers): List<Pair<String, String>> =
        (0 until h.size).map { i -> h.name(i) to redactor.header(h.name(i), h.value(i)) }

    /** Unzips as much as there is: a truncated body ends in the middle of the gzip stream. */
    private fun gunzip(bytes: ByteArray): ByteArray {
        val out = Buffer()
        try {
            GZIPInputStream(bytes.inputStream()).use { input ->
                val chunk = ByteArray(8 * 1024)
                while (out.size <= maxBodyBytes) {
                    val n = input.read(chunk)
                    if (n < 0) break
                    out.write(chunk, 0, n)
                }
            }
        } catch (_: IOException) {
            if (out.size == 0L) return bytes
        }
        return out.readByteArray()
    }

    /** [size] is that of the whole body, of which [buffer] may only hold the start. */
    private fun bodyText(buffer: Buffer, contentType: String?, size: Long): String {
        if (!Format.isTextContentType(contentType) && !isProbablyUtf8(buffer)) return "(binary body, ${Format.bytes(size)})"
        val text = buffer.readUtf8(minOf(buffer.size, maxBodyBytes))
        val suffix = if (size > maxBodyBytes) "\n… (truncated at ${Format.bytes(maxBodyBytes)})" else ""
        return redactor.body(text) + suffix
    }

    private fun isProbablyUtf8(buffer: Buffer): Boolean = try {
        val prefix = Buffer()
        buffer.copyTo(prefix, 0, minOf(buffer.size, 64))
        var ok = true
        for (i in 0 until 16) {
            if (prefix.exhausted()) break
            val cp = prefix.readUtf8CodePoint()
            if (Character.isISOControl(cp) && !Character.isWhitespace(cp)) { ok = false; break }
        }
        ok
    } catch (_: Exception) {
        false
    }

    /**
     * Keeps the first [limit] bytes of a request body and counts the rest, so a large upload never ends up in memory.
     * When the length is known there is nothing to count, so it stops reading the file early.
     */
    private class BodyHead(private val limit: Long, private val contentLength: Long) : Sink {
        val kept = Buffer()
        var size = 0L
            private set

        fun read(body: RequestBody) {
            try {
                buffer().also { body.writeTo(it) }.flush()
            } catch (e: IOException) {
                if (e !== ENOUGH) throw e
                size = contentLength
            }
        }

        override fun write(source: Buffer, byteCount: Long) {
            val keep = minOf(byteCount, limit - kept.size)
            if (keep > 0) kept.write(source, keep)
            source.skip(byteCount - keep)
            size += byteCount
            if (size > limit && contentLength >= 0) throw ENOUGH
        }

        override fun flush() = Unit
        override fun timeout(): Timeout = Timeout.NONE
        override fun close() = Unit
    }

    private companion object {
        val ENOUGH = IOException("Loupe has read enough of the body")
        val LOOKUP_EXECUTOR: Executor = Executors.newSingleThreadExecutor { r -> Thread(r, "loupe-dns").apply { isDaemon = true } }
    }
}
