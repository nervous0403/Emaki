package com.emaki.data.reader

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.network.ImageHttpClient
import com.emaki.domain.reader.OriginalImage
import com.emaki.domain.reader.PageBytesFetcher
import com.emaki.domain.reader.PageImageMime
import com.emaki.domain.reader.ReaderGalleryRef
import com.emaki.domain.reader.ReaderImageUrls
import com.emaki.domain.reader.ReaderOriginalImageLoader
import com.emaki.domain.reader.ReaderPage
import com.emaki.domain.reader.ReaderPageAddress
import com.emaki.domain.reader.ReaderPageSource

/**
 * Resolves the showpage's original (`fullimg`) image, follows its redirect through the
 * redirect-capable image client and retries once with the skip-hath key when the first attempt
 * fails. If the original cannot be fetched it falls back to the standard page image and reports
 * why through [OriginalImage.originalError]. Offline page files are returned as-is.
 */
class RemoteOriginalImageLoader(
    private val pageSource: ReaderPageSource,
    private val bytesFetcher: PageBytesFetcher,
    private val imageHttpClient: ImageHttpClient,
    private val logSink: (String) -> Unit = {},
) : ReaderOriginalImageLoader {
    override suspend fun loadOriginal(
        gallery: ReaderGalleryRef,
        page: ReaderPage,
    ): AppResult<OriginalImage> {
        val address = when (val resolved = pageSource.resolvePage(gallery, page)) {
            is AppResult.Failure -> return resolved
            is AppResult.Success -> resolved.value
        }
        return when (address) {
            is ReaderPageAddress.LocalFile -> when (val bytes = bytesFetcher.fetch(address)) {
                is AppResult.Failure -> bytes
                is AppResult.Success -> AppResult.Success(
                    OriginalImage(
                        bytes = bytes.value,
                        mimeType = PageImageMime.detect(bytes.value, address.path),
                        isOriginal = true,
                    ),
                )
            }
            is ReaderPageAddress.Remote -> loadRemote(address)
        }
    }

    private suspend fun loadRemote(address: ReaderPageAddress.Remote): AppResult<OriginalImage> {
        val originalUrl = address.originalImageUrl?.takeIf { it.isNotBlank() }
        val originalError: AppError = if (originalUrl != null) {
            when (val original = fetchOriginal(originalUrl, address)) {
                is AppResult.Success -> return AppResult.Success(
                    OriginalImage(
                        bytes = original.value,
                        mimeType = PageImageMime.detect(original.value, originalUrl),
                        isOriginal = true,
                    ),
                )
                is AppResult.Failure -> original.error
            }
        } else {
            AppError.Parse(pageType = "showpage", missingFields = listOf("original_image"))
        }
        logSink("[original-image] falling back to standard image: ${originalError.messageKey}")
        return when (val fallback = bytesFetcher.fetch(address)) {
            is AppResult.Failure -> fallback
            is AppResult.Success -> AppResult.Success(
                OriginalImage(
                    bytes = fallback.value,
                    mimeType = PageImageMime.detect(fallback.value, address.imageUrl),
                    isOriginal = false,
                    originalError = originalError,
                ),
            )
        }
    }

    private suspend fun fetchOriginal(
        url: String,
        address: ReaderPageAddress.Remote,
    ): AppResult<ByteArray> {
        val first = imageHttpClient.fetchBytes(url, address.referer, followRedirects = true)
        if (first is AppResult.Success) return first
        val error = (first as AppResult.Failure).error
        if (error == AppError.Cancelled || error == AppError.Offline || error is AppError.RateLimited) return first
        val retryUrl = ReaderImageUrls.withSkipHath(url, address.skipHathKey)
        if (retryUrl == url) return first
        logSink("[original-image] retrying with skip-hath key")
        return imageHttpClient.fetchBytes(retryUrl, address.referer, followRedirects = true)
    }
}
