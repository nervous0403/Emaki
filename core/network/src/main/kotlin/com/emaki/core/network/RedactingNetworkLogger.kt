package com.emaki.core.network

import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

fun interface NetworkLogSink {
    fun log(line: String)

    companion object {
        val NoOp: NetworkLogSink = NetworkLogSink { }
    }
}

internal object NetworkLogRedactor {
    const val REDACTED = "[REDACTED]"

    private val SENSITIVE_HEADERS = setOf(
        "cookie",
        "set-cookie",
        "authorization",
        "proxy-authorization",
    )

    private val SENSITIVE_QUERY_PARAMS = setOf(
        "ipb_member_id",
        "ipb_pass_hash",
        "igneous",
        "sk",
        "sn",
        "f_shash",
        "token",
        "password",
        "passwd",
        "pass",
        "auth",
        "authorization",
        "cookie",
        "session",
        "sessionid",
        "session_id",
        "sid",
        "secret",
        "key",
        "api_key",
        "apikey",
        "access_token",
        "refresh_token",
    )

    fun isSensitiveHeader(name: String): Boolean = name.lowercase(Locale.ROOT) in SENSITIVE_HEADERS

    fun isSensitiveQueryParam(name: String): Boolean = name.lowercase(Locale.ROOT) in SENSITIVE_QUERY_PARAMS

    fun sanitizeHeader(name: String, value: String): String =
        if (isSensitiveHeader(name)) REDACTED else value

    fun sanitizeUrl(url: HttpUrl): String {
        if (url.querySize == 0) return url.toString()
        val base = url.newBuilder().query(null).build().toString()
        val query = (0 until url.querySize).joinToString("&") { index ->
            val name = url.queryParameterName(index)
            val value = if (isSensitiveQueryParam(name)) REDACTED else url.queryParameterValue(index)
            if (value == null) name else "$name=$value"
        }
        return "$base?$query"
    }
}

internal class RedactingNetworkLogInterceptor(
    private val enabled: Boolean,
    private val sink: NetworkLogSink,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!enabled) return chain.proceed(request)
        val startNanos = System.nanoTime()
        sink.log("--> ${request.method} ${NetworkLogRedactor.sanitizeUrl(request.url)}")
        logHeaders(request.headers)
        val response = try {
            chain.proceed(request)
        } catch (e: IOException) {
            sink.log("<-- FAILED ${e.javaClass.simpleName} ${elapsedMillis(startNanos)}ms")
            throw e
        }
        sink.log("<-- ${response.code} ${response.message} ${elapsedMillis(startNanos)}ms")
        logHeaders(response.headers)
        return response
    }

    private fun logHeaders(headers: Headers) {
        for (index in 0 until headers.size) {
            val name = headers.name(index)
            sink.log("    $name: ${NetworkLogRedactor.sanitizeHeader(name, headers.value(index))}")
        }
    }

    private fun elapsedMillis(startNanos: Long): Long =
        TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos).coerceAtLeast(0L)
}
