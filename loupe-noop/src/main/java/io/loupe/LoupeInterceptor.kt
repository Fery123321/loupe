package io.loupe

import okhttp3.Interceptor
import okhttp3.Response

/** No-op: passes every request straight through. */
class LoupeInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response = chain.proceed(chain.request())
}
