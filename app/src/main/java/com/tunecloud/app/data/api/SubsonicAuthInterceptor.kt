package com.tunecloud.app.data.api

import com.tunecloud.app.domain.model.ServerConfig
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ActiveServerHolder @Inject constructor() {
    private val ref = AtomicReference<ServerConfig?>(null)

    fun get(): ServerConfig? = ref.get()
    fun set(config: ServerConfig?) {
        ref.set(config)
        SubsonicUrlBuilder.setActiveServerScope(config?.normalizedBaseUrl())
    }
}

class SubsonicAuthInterceptor @Inject constructor(
    private val serverHolder: ActiveServerHolder,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        // Allow explicit full URL requests (e.g. direct ping during login) to pass through unchanged
        if (original.url.host != "tunecloud.local") {
            return chain.proceed(original)
        }

        val config = serverHolder.get()
            ?: throw IOException("TuneCloud server is not configured")
        val baseHttpUrl = config.normalizedBaseUrl().toHttpUrlOrNull()
            ?: throw IOException("Invalid server URL: ${config.baseUrl}")

        val newUrlBuilder = baseHttpUrl.newBuilder()
        original.url.encodedPathSegments.filter { it.isNotEmpty() }.forEach { segment ->
            newUrlBuilder.addEncodedPathSegment(segment)
        }
        for (i in 0 until original.url.querySize) {
            newUrlBuilder.addQueryParameter(
                original.url.queryParameterName(i),
                original.url.queryParameterValue(i),
            )
        }

        SubsonicAuth.authQueryParams(config).forEach { (key, value) ->
            if (original.url.queryParameter(key) == null) {
                newUrlBuilder.addQueryParameter(key, value)
            }
        }

        val rewritten = original.newBuilder()
            .url(newUrlBuilder.build())
            .build()
        return chain.proceed(rewritten)
    }
}
