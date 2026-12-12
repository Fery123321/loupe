package io.loupe

import io.loupe.internal.LoupeCore
import okhttp3.Interceptor
import okhttp3.Response

/**
 * OkHttp interceptor that records every call for the Network inspector and applies the
 * Network simulator (offline, delay, failures, mock rules).
 *
 * ```
 * OkHttpClient.Builder().addInterceptor(LoupeInterceptor()).build()
 * ```
 * Add it as the **last** application interceptor so it sees the final request (auth headers etc.).
 * Works with OkHttp 4.x and 5.x.
 */
class LoupeInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val core = LoupeCore.instance ?: return chain.proceed(chain.request())
        return core.network.intercept(chain)
    }
}
