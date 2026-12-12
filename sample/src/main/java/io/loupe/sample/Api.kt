package io.loupe.sample

import io.loupe.Loupe
import io.loupe.LoupeInterceptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import timber.log.Timber
import java.util.concurrent.TimeUnit

object Api {
    private val json = "application/json".toMediaType()

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        // Your own interceptors first (auth, headers)…
        .addInterceptor { chain ->
            val b = chain.request().newBuilder().header("X-Api-Key", "sample-secret-key")
            Session.token?.let { b.header("Authorization", "Bearer $it") }
            chain.proceed(b.build())
        }
        // …Loupe last, so it sees the final request. That is the whole network integration.
        .addInterceptor(LoupeInterceptor())
        .build()

    class Sample(val label: String, val build: () -> Request)

    private fun url(path: String) = DebugSettings.baseUrl + path

    val samples = listOf(
        Sample("Load profile (GET 200)") { Request.Builder().url(url("/get?user=${DebugSettings.fakeUserId.value}&page_size=${DebugSettings.pageSize.value}")).build() },
        Sample("Log in (POST, password is redacted)") {
            Request.Builder().url(url("/post"))
                .post("""{"email":"qa@example.com","password":"hunter2","remember":true}""".toRequestBody(json)).build()
        },
        Sample("Not found (404)") { Request.Builder().url("https://httpbin.org/status/404").build() },
        Sample("Unauthorized (401)") { Request.Builder().url("https://httpbin.org/status/401").build() },
        Sample("Server error (500)") { Request.Builder().url("https://httpbin.org/status/500").build() },
        Sample("Slow request (3 s)") { Request.Builder().url("https://httpbin.org/delay/3").build() },
        Sample("Load image (PNG)") { Request.Builder().url("https://httpbin.org/image/png").build() },
        Sample("Gzip response") { Request.Builder().url("https://httpbin.org/gzip").build() },
        Sample("Form POST with pin") {
            Request.Builder().url("https://httpbin.org/post")
                .post("account=1234&pin=9999".toRequestBody("application/x-www-form-urlencoded".toMediaType())).build()
        },
        Sample("Unknown host (fails)") { Request.Builder().url("https://does-not-exist.invalid/").build() },
    )

    /** Runs a request and returns a one-line result for the screen. */
    suspend fun run(sample: Sample): String = withContext(Dispatchers.IO) {
        Loupe.event("Requested: ${sample.label}")
        try {
            client.newCall(sample.build()).execute().use { r ->
                val msg = "${r.code} ${sample.label}"
                if (r.isSuccessful) Timber.d(msg) else Timber.w("Request failed: %s", msg)
                msg
            }
        } catch (e: Exception) {
            Timber.e(e, "Request crashed: %s", sample.label)
            "ERROR ${e.javaClass.simpleName}: ${e.message}"
        }
    }
}
