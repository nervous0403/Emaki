package com.emaki.data.reader

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.network.ImageHttpClient
import com.emaki.domain.reader.PageBytesFetcher
import com.emaki.domain.reader.ReaderImageUrls
import com.emaki.domain.reader.ReaderPageAddress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Fetches encoded page bytes from the image client or from an offline page file. When a remote
 * page image fails and the showpage provided a skip-hath key, the fetch is retried once with the
 * `nl` query parameter appended (alternate image server).
 */
class PageBytesFetcherImpl(
    private val imageHttpClient: ImageHttpClient,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : PageBytesFetcher {
    override suspend fun fetch(address: ReaderPageAddress): AppResult<ByteArray> = when (address) {
        is ReaderPageAddress.Remote -> fetchRemote(address)
        is ReaderPageAddress.LocalFile -> readLocal(address.path)
    }

    private suspend fun fetchRemote(address: ReaderPageAddress.Remote): AppResult<ByteArray> {
        val first = imageHttpClient.fetchBytes(address.imageUrl, address.referer)
        if (first is AppResult.Success) return first
        val error = (first as AppResult.Failure).error
        if (error == AppError.Cancelled || error == AppError.Offline || error is AppError.RateLimited) return first
        val retryUrl = ReaderImageUrls.withSkipHath(address.imageUrl, address.skipHathKey)
        if (retryUrl == address.imageUrl) return first
        return imageHttpClient.fetchBytes(retryUrl, address.referer)
    }

    private suspend fun readLocal(path: String): AppResult<ByteArray> = withContext(ioDispatcher) {
        val file = File(path)
        if (!file.isFile) {
            return@withContext AppResult.Failure(AppError.Storage("missing_page_file"))
        }
        try {
            currentCoroutineContext().ensureActive()
            val bytes = file.readBytes()
            if (bytes.isEmpty()) {
                AppResult.Failure(AppError.Parse(pageType = "page_image", missingFields = listOf("body")))
            } else {
                AppResult.Success(bytes)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            AppResult.Failure(AppError.Storage(e.message ?: "read_failed"))
        }
    }
}
