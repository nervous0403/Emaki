package com.emaki.core.network

/** Result of a streamed file download; contains only JDK types so OkHttp stays internal. */
data class DownloadedFile(
    val path: String,
    val sizeBytes: Long,
    val statusCode: Int,
    val contentType: String?,
    val finalUrl: String,
)
