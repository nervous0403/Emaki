package com.emaki.data.remote

import com.emaki.core.common.connectivity.ConnectivityChecker
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.network.DownloadedFile
import com.emaki.core.network.HttpBody
import com.emaki.core.network.HttpClient
import com.emaki.core.network.HttpMethod
import com.emaki.core.network.HttpRequest
import com.emaki.core.network.SiteContext
import com.emaki.core.parser.GalleryUrlBuilder
import java.io.File
import java.net.URLEncoder

/** Site page transport used by repositories; keeps OkHttp types out of repository code. */
class SiteContentSource(
    private val httpClientProvider: () -> HttpClient,
    private val baseUrlProvider: () -> String,
    private val apiUrlOverride: String? = null,
    private val signedIn: () -> Boolean = { false },
    private val signOutAction: () -> Unit = {},
    private val connectivity: ConnectivityChecker = ConnectivityChecker { true },
    private val downloadClientProvider: () -> HttpClient = { httpClientProvider() },
) {
    constructor(
        httpClient: HttpClient,
        baseUrlProvider: () -> String,
        apiUrlOverride: String? = null,
        signedIn: () -> Boolean = { false },
        signOutAction: () -> Unit = {},
        connectivity: ConnectivityChecker = ConnectivityChecker { true },
    ) : this({ httpClient }, baseUrlProvider, apiUrlOverride, signedIn, signOutAction, connectivity)

    private data class CachedUrlBuilder(
        val baseUrl: String,
        val builder: GalleryUrlBuilder,
    )

    @Volatile
    private var cachedUrlBuilder: CachedUrlBuilder? = null

    /** Rebuilt when the active site's base URL changes (E4-01 site switching). */
    val urlBuilder: GalleryUrlBuilder
        get() {
            val base = baseUrlProvider()
            val cached = cachedUrlBuilder
            if (cached != null && cached.baseUrl == base) return cached.builder
            return GalleryUrlBuilder(base).also { cachedUrlBuilder = CachedUrlBuilder(base, it) }
        }

    val apiUrl: String get() = apiUrlOverride ?: urlBuilder.apiUrl()

    fun isSignedIn(): Boolean = signedIn()

    fun signOut() = signOutAction()

    suspend fun getText(
        url: String,
        headers: Map<String, String> = emptyMap(),
    ): AppResult<String> = execute(HttpRequest.get(url, headers))

    suspend fun postFormText(url: String, form: Map<String, String>): AppResult<String> =
        postFormText(url, form.entries.map { it.key to it.value })

    /** Form POST preserving key order and repeated keys such as `modifygids[]`. */
    suspend fun postFormText(url: String, form: List<Pair<String, String>>): AppResult<String> {
        val encoded = form.joinToString("&") { (key, value) ->
            "${encode(key)}=${encode(value)}"
        }
        val request = HttpRequest(
            url = url,
            method = HttpMethod.POST,
            body = HttpBody(encoded.toByteArray(Charsets.UTF_8), FORM_CONTENT_TYPE),
        )
        return execute(request)
    }

    suspend fun postJsonText(url: String, json: String): AppResult<String> {
        val request = HttpRequest(
            url = url,
            method = HttpMethod.POST,
            body = HttpBody(json.toByteArray(Charsets.UTF_8), JSON_CONTENT_TYPE),
        )
        return execute(request)
    }

    /** Streams a binary response (archive/file) to [target] through the download client role. */
    suspend fun downloadToFile(
        url: String,
        target: File,
        headers: Map<String, String> = emptyMap(),
        onProgress: (Long, Long?) -> Unit = { _, _ -> },
    ): AppResult<DownloadedFile> {
        if (!connectivity.isOnline()) return AppResult.Failure(AppError.Offline)
        return downloadClientProvider().downloadToFile(HttpRequest.get(url, headers), target, onProgress)
    }

    private suspend fun execute(request: HttpRequest): AppResult<String> {
        if (!connectivity.isOnline()) return AppResult.Failure(AppError.Offline)
        return when (val result = httpClientProvider().execute(request)) {
            is AppResult.Success -> AppResult.Success(result.value.text())
            is AppResult.Failure -> result
        }
    }

    companion object {
        private const val FORM_CONTENT_TYPE = "application/x-www-form-urlencoded"
        private const val JSON_CONTENT_TYPE = "application/json"

        fun from(
            siteContext: SiteContext,
            connectivity: ConnectivityChecker = ConnectivityChecker { true },
        ): SiteContentSource = SiteContentSource(
            httpClientProvider = { siteContext.httpClient },
            baseUrlProvider = { siteContext.baseUrl },
            signedIn = { siteContext.isSignedIn() },
            signOutAction = { siteContext.signOut() },
            connectivity = connectivity,
        )
        private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
    }
}
