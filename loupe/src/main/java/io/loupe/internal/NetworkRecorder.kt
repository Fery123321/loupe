package io.loupe.internal

import okhttp3.Headers
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import java.io.IOException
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
                Thread.sleep(delay.toLong())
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
                val buffer = Buffer()
                body.writeTo(buffer)
                size = buffer.size
                bodyText(buffer, body.contentType()?.toString(), null)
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
        val text: String? = try {
            val peek = response.peekBody(maxBodyBytes)
            val bytes = peek.bytes()
            size = response.body.contentLength().takeIf { it >= 0 } ?: bytes.size.toLong()
            val gzipped = response.header("Content-Encoding").equals("gzip", ignoreCase = true)
            val raw = if (gzipped) runCatching { GZIPInputStream(bytes.inputStream()).readBytes() }.getOrDefault(bytes) else bytes
            if (contentType?.startsWith("image/") == true) {
                image = raw
                "(image ${Format.bytes(raw.size.toLong())})"
            } else {
                val buffer = Buffer().write(raw)
                if (raw.isEmpty()) null else bodyText(buffer, contentType, if (bytes.size >= maxBodyBytes) maxBodyBytes else null)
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

    private fun bodyText(buffer: Buffer, contentType: String?, truncatedAt: Long?): String {
        val size = buffer.size
        if (!Format.isTextContentType(contentType) && !isProbablyUtf8(buffer)) return "(binary body, ${Format.bytes(size)})"
        val text = buffer.readUtf8(minOf(size, maxBodyBytes))
        val suffix = if (size > maxBodyBytes || truncatedAt != null) "\n… (truncated at ${Format.bytes(maxBodyBytes)})" else ""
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

    private companion object {
        val LOOKUP_EXECUTOR: Executor = Executors.newSingleThreadExecutor { r -> Thread(r, "loupe-dns").apply { isDaemon = true } }
    }
}
