package com.emaki.core.network

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody

enum class HttpMethod {
    GET,
    HEAD,
    POST,
    PUT,
    PATCH,
    DELETE,
}

class HttpBody(
    val bytes: ByteArray,
    val contentType: String? = null,
)

data class HttpRequest(
    val url: String,
    val method: HttpMethod = HttpMethod.GET,
    val headers: Map<String, String> = emptyMap(),
    val body: HttpBody? = null,
) {
    companion object {
        fun get(url: String, headers: Map<String, String> = emptyMap()): HttpRequest =
            HttpRequest(url = url, method = HttpMethod.GET, headers = headers)
    }
}

internal fun HttpRequest.toOkHttpRequest(): Request? {
    val httpUrl = url.toHttpUrlOrNull() ?: return null
    val builder = Request.Builder().url(httpUrl)
    for ((name, value) in headers) {
        builder.header(name, value)
    }
    when (method) {
        HttpMethod.GET -> builder.get()
        HttpMethod.HEAD -> builder.head()
        HttpMethod.POST -> builder.post(body.toRequestBody())
        HttpMethod.PUT -> builder.put(body.toRequestBody())
        HttpMethod.PATCH -> builder.patch(body.toRequestBody())
        HttpMethod.DELETE -> if (body != null) builder.delete(body.toRequestBody()) else builder.delete()
    }
    return builder.build()
}

private fun HttpBody?.toRequestBody(): RequestBody =
    this?.bytes?.toRequestBody(contentType?.toMediaTypeOrNull())
        ?: ByteArray(0).toRequestBody(null)
