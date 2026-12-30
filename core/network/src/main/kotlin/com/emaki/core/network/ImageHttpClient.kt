package com.emaki.core.network

import com.emaki.core.common.connectivity.ConnectivityChecker
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Image binary transport shared by the reader page pipeline and downloads. It reuses the
 * cookie-carrying image client, always sends a Referer, reports image-source failures to the
 * site's [ImageSourcePolicy] and rejects HTML error/login pages masquerading as images.
 * The transport can be swapped in place when network settings rebuild the site policy.
 */
class ImageHttpClient(
    httpClient: HttpClient,
    policy: SiteNetworkPolicy,
    private val connectivity: ConnectivityChecker = ConnectivityChecker { true },
    private val sourceForHost: (String) -> ImageSource? = ImageSourcePolicy::sourceForHost,
    private val logSink: (String) -> Unit = {},
    redirectingHttpClient: HttpClient = httpClient,
) {
    @Volatile
    private var activeHttpClient: HttpClient = httpClient

    @Volatile
    private var activePolicy: SiteNetworkPolicy = policy

    @Volatile
    private var activeRedirectingHttpClient: HttpClient = redirectingHttpClient

    /** Applies a rebuilt image client / redirect client / site network policy for later requests. */
    fun updateTransport(
        httpClient: HttpClient,
        policy: SiteNetworkPolicy,
        redirectingHttpClient: HttpClient = httpClient,
    ) {
        activeHttpClient = httpClient
        activePolicy = policy
        activeRedirectingHttpClient = redirectingHttpClient
    }

    suspend fun fetch(
        url: String,
        referer: String,
        extraHeaders: Map<String, String> = emptyMap(),
    ): AppResult<RawResponse> = execute(activeHttpClient, url, referer, extraHeaders)

    /**
     * Fetches an image URL that may answer with a 3xx redirect (the site's `fullimg` original
     * link). The redirect is followed by the redirect-capable image client so the Referer header
     * is preserved across the hop to the image server.
     */
    suspend fun fetchFollowingRedirects(
        url: String,
        referer: String,
        extraHeaders: Map<String, String> = emptyMap(),
    ): AppResult<RawResponse> = execute(activeRedirectingHttpClient, url, referer, extraHeaders)

    suspend fun fetchBytes(
        url: String,
        referer: String,
        extraHeaders: Map<String, String> = emptyMap(),
        followRedirects: Boolean = false,
    ): AppResult<ByteArray> {
        val response = when (
            val result = if (followRedirects) {
                fetchFollowingRedirects(url, referer, extraHeaders)
            } else {
                fetch(url, referer, extraHeaders)
            }
        ) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.value
        }
        val contentType = response.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase()
        if (!isImageContentType(contentType)) {
            logSink("[image-client] unexpected content-type=$contentType")
            return AppResult.Failure(
                AppError.Parse(
                    pageType = "page_image",
                    missingFields = listOf("content_type"),
                    detail = contentType,
                ),
            )
        }
        if (response.body.isEmpty()) {
            return AppResult.Failure(
                AppError.Parse(pageType = "page_image", missingFields = listOf("body")),
            )
        }
        return AppResult.Success(response.body)
    }

    private suspend fun execute(
        client: HttpClient,
        url: String,
        referer: String,
        extraHeaders: Map<String, String>,
    ): AppResult<RawResponse> {
        require(referer.isNotBlank()) { "referer must not be blank" }
        if (!connectivity.isOnline()) return AppResult.Failure(AppError.Offline)
        val policy = activePolicy
        val request = policy.imageRequest(url = url, referer = referer, extraHeaders = extraHeaders)
        val host = url.toHttpUrlOrNull()?.host.orEmpty()
        val source = sourceForHost(host)
        val result = client.execute(request)
        when (result) {
            is AppResult.Success -> source?.let { policy.imageSources.onSuccess(it) }
            is AppResult.Failure -> {
                val error = result.error
                if (error != AppError.Offline && error != AppError.Cancelled) {
                    source?.let { policy.imageSources.onFailure(it) }
                }
            }
        }
        return result
    }

    private fun isImageContentType(contentType: String?): Boolean {
        if (contentType.isNullOrEmpty()) return true
        return contentType.startsWith("image/") ||
            contentType == "application/octet-stream" ||
            contentType == "binary/octet-stream"
    }
}
