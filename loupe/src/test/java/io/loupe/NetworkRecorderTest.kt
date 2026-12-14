package io.loupe

import io.loupe.internal.BugReportBuilder
import io.loupe.internal.MockRule
import io.loupe.internal.NetworkRecorder
import io.loupe.internal.NetworkStore
import io.loupe.internal.Redactor
import io.loupe.internal.Simulator
import io.loupe.internal.TimelineStore
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import okio.Buffer
import okio.GzipSink
import okio.buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.net.UnknownHostException
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
class NetworkRecorderTest {
    private val server = MockWebServer()
    private val store = NetworkStore(100)
    private val timeline = TimelineStore(100)
    private val simulator = Simulator(null)
    private lateinit var client: OkHttpClient

    @Before fun setUp() {
        server.start()
        val recorder = NetworkRecorder(
            store, simulator, Redactor(setOf("Authorization"), setOf("password")), 1024 * 1024, timeline,
            random = Random(1),
        )
        client = OkHttpClient.Builder()
            .addInterceptor { recorder.intercept(it) }
            .build()
    }

    @After fun tearDown() = server.close()

    private fun get(path: String) = client.newCall(Request.Builder().url(server.url(path)).header("Authorization", "Bearer secret").build()).execute()

    @Test fun recordsSuccessfulCallWithRedaction() {
        server.enqueue(MockResponse.Builder().code(200).addHeader("Content-Type", "application/json").body("""{"password":"p","name":"Ann"}""").build())
        val body = get("/users/1").use { it.body.string() }
        assertTrue("app still receives the original body", body.contains("\"password\":\"p\""))
        // the real server also received the real header
        assertEquals("Bearer secret", server.takeRequest().headers["Authorization"])

        val tx = store.items.value.single()
        assertEquals(200, tx.responseCode)
        assertEquals("GET", tx.method)
        assertEquals("/users/1", tx.path)
        assertEquals(Redactor.MASK, tx.requestHeaders.first { it.first == "Authorization" }.second)
        assertFalse(tx.responseBody!!.contains("\"p\""))
        assertTrue(tx.responseBody.contains("Ann"))
        assertNotNull(tx.durationMs)
        assertFalse(tx.isError)
        assertTrue(timeline.items.value.any { it.text.contains("/users/1") })
    }

    @Test fun recordsConnectionDetailsForPlainHttp() {
        val recorder = NetworkRecorder(
            store, simulator, Redactor(emptySet(), emptySet()), 1024, null,
            ipLookup = { "10.1.2.3" }, lookupExecutor = { it.run() },
        )
        val plain = OkHttpClient.Builder().addInterceptor { recorder.intercept(it) }.build()
        server.enqueue(MockResponse.Builder().code(200).body("hello").build())
        plain.newCall(Request.Builder().url(server.url("/plain")).post("abc".toRequestBody()).build()).execute().close()

        val tx = store.items.value.single()
        assertFalse(tx.isHttps)
        assertNull(tx.tlsVersion)
        assertNull(tx.cipherSuite)
        assertEquals("application interceptors have no connection, so the IP comes from the lookup", "10.1.2.3", tx.hostIp)
        assertTrue(tx.receivedAt!! >= tx.startedAt)
        assertEquals(3L, tx.requestSize)
        assertEquals(tx.requestSize + tx.responseSize, tx.totalSize)
    }

    @Test fun recordsTlsAndConnectedIpAsNetworkInterceptor() {
        val cert = HeldCertificate.Builder().addSubjectAlternativeName(server.hostName).build()
        val serverCerts = HandshakeCertificates.Builder().heldCertificate(cert).build()
        val clientCerts = HandshakeCertificates.Builder().addTrustedCertificate(cert.certificate).build()
        val tls = MockWebServer()
        tls.useHttps(serverCerts.sslSocketFactory())
        tls.start()
        try {
            val recorder = NetworkRecorder(
                store, simulator, Redactor(emptySet(), emptySet()), 1024, null,
                ipLookup = { error("not needed: the connection is visible") }, lookupExecutor = { it.run() },
            )
            val https = OkHttpClient.Builder()
                .sslSocketFactory(clientCerts.sslSocketFactory(), clientCerts.trustManager)
                .addNetworkInterceptor { recorder.intercept(it) }
                .build()
            tls.enqueue(MockResponse.Builder().code(200).body("secure").build())
            https.newCall(Request.Builder().url(tls.url("/secure")).build()).execute().close()

            val tx = store.items.value.single()
            assertTrue(tx.isHttps)
            assertNotNull(tx.tlsVersion)
            assertTrue(tx.tlsVersion!!.startsWith("TLSv1"))
            assertNotNull(tx.cipherSuite)
            assertEquals(java.net.InetAddress.getByName(tls.hostName).hostAddress, tx.hostIp)
        } finally {
            tls.close()
        }
    }

    @Test fun recordsRequestBodyAndHttpErrors() {
        server.enqueue(MockResponse.Builder().code(422).body("""{"error":"bad"}""").build())
        client.newCall(
            Request.Builder().url(server.url("/login"))
                .post("""{"email":"a","password":"hunter2"}""".toRequestBody("application/json".toMediaType())).build(),
        ).execute().close()
        val tx = store.items.value.single()
        assertEquals(422, tx.responseCode)
        assertTrue(tx.isError)
        assertFalse(tx.requestBody!!.contains("hunter2"))
        // server got the unredacted body
        assertTrue(server.takeRequest().body!!.utf8().contains("hunter2"))
    }

    @Test fun decodesGzipBodies() {
        val gz = Buffer().also { b -> GzipSink(b).buffer().use { it.writeUtf8("""{"zipped":true}""") } }
        server.enqueue(MockResponse.Builder().code(200).addHeader("Content-Encoding", "gzip").addHeader("Content-Type", "application/json").body(gz).build())
        // Ask for gzip explicitly so OkHttp does not unzip transparently.
        client.newCall(Request.Builder().url(server.url("/gz")).header("Accept-Encoding", "gzip").build()).execute().close()
        assertTrue(store.items.value.single().responseBody!!.contains("zipped"))
    }

    @Test fun offlineModeFailsWithoutHittingServer() {
        simulator.update { it.copy(offline = true) }
        try { get("/x").close(); fail("expected UnknownHostException") } catch (_: UnknownHostException) { }
        assertEquals(0, server.requestCount)
        val tx = store.items.value.single()
        assertTrue(tx.isFailed)
        assertNotNull(tx.simulated)
    }

    @Test fun mockRuleReplacesResponse() {
        simulator.upsertRule(MockRule(name = "Profile down", method = "GET", urlContains = "/profile", code = 503, body = """{"maintenance":true}"""))
        val (code, body) = get("/v1/profile").use { it.code to it.body.string() }
        assertEquals(503, code)
        assertEquals("""{"maintenance":true}""", body)
        assertEquals(0, server.requestCount)
        assertEquals("Profile down", store.items.value.single().mockedBy)

        // other URLs still go to the server
        server.enqueue(MockResponse.Builder().code(200).body("ok").build())
        assertEquals(200, get("/v1/orders").use { it.code })
        assertNull(store.items.value.first().mockedBy)
    }

    @Test fun failureRateOf100AlwaysFails() {
        simulator.update { it.copy(failureRate = 100) }
        try { get("/y").close(); fail("expected IOException") } catch (_: java.io.IOException) { }
        assertTrue(store.items.value.single().isFailed)
    }

    @Test fun harExportContainsEntries() {
        server.enqueue(MockResponse.Builder().code(201).body("created").build())
        get("/items").close()
        val text = java.io.StringWriter().also { BugReportBuilder.writeHar(RuntimeEnvironment.getApplication(), store.items.value, it) }.toString()
        val har = org.json.JSONObject(text)
        val entries = har.getJSONObject("log").getJSONArray("entries")
        assertEquals(1, entries.length())
        val e = entries.getJSONObject(0)
        assertEquals(201, e.getJSONObject("response").getInt("status"))
        assertEquals("1.2", har.getJSONObject("log").getString("version"))
    }
}
