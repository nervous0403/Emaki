package com.emaki.core.network

import java.nio.charset.Charset
import java.util.Locale

/**
 * Transport-agnostic response. Deliberately excludes OkHttp types so callers in
 * data/domain never see `okhttp3.Response`.
 */
class RawResponse(
    val url: String,
    val statusCode: Int,
    val headers: Map<String, List<String>>,
    val body: ByteArray,
    val charset: Charset,
    val durationMillis: Long,
) {
    val isSuccessful: Boolean get() = statusCode in 200..299

    fun header(name: String): String? = headers[name.lowercase(Locale.ROOT)]?.firstOrNull()

    fun text(): String = String(body, charset)
}
