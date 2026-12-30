package com.emaki.data.reader

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.parser.ShowPageParseResult
import com.emaki.core.parser.ShowPageParser
import com.emaki.core.parser.ShowPageUrlParser
import com.emaki.data.remote.SiteContentSource
import com.emaki.data.remote.toAppError
import com.emaki.domain.diagnostics.ParseFailureRecorder
import com.emaki.domain.gallery.GalleryPreviewItem
import com.emaki.domain.gallery.GalleryRepository
import com.emaki.domain.reader.ReaderGalleryRef
import com.emaki.domain.reader.ReaderPage
import com.emaki.domain.reader.ReaderPageAddress
import com.emaki.domain.reader.ReaderPageList
import com.emaki.domain.reader.ReaderPageSource
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Remote reader source backed by the site's gallery detail/preview pages and showpage HTML.
 * Page addresses are resolved lazily: the first detail page gives page 1..N preview links,
 * remaining preview pages are fetched on demand, and showpages are fetched with the gallery
 * detail URL as Referer (site cookies come from the shared CookieStore).
 */
class RemoteReaderPageSource(
    private val galleryRepository: GalleryRepository,
    private val source: SiteContentSource,
) : ReaderPageSource {
    private data class PreviewRef(
        val pageToken: String,
        val pageNumber: Int,
        val title: String?,
    )

    private class GalleryState {
        var previewPerPage: Int? = null
        var previewPages: Int? = null
        val refs = HashMap<Int, PreviewRef>()
    }

    private val stateLock = Any()
    private val states = object : LinkedHashMap<String, GalleryState>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, GalleryState>?): Boolean =
            size > MAX_GALLERY_STATES
    }

    override suspend fun getPageList(gallery: ReaderGalleryRef): AppResult<ReaderPageList> {
        val cleanRef = gallery.copy(token = gallery.token.trim())
        val detail = when (
            val result = galleryRepository.getDetail(cleanRef.gid, cleanRef.token, forceRefresh = true)
        ) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.value
        }
        val preview = detail.preview
        val firstItems = preview?.items.orEmpty()
        val totalPages = detail.pageCount ?: firstItems.maxOfOrNull { it.pageNumber } ?: 0
        if (totalPages <= 0) {
            return AppResult.Failure(
                AppError.Parse(pageType = "reader_pages", missingFields = listOf("page_count")),
            )
        }
        val previewPages = detail.previewPages ?: preview?.pagination?.totalPages
        val refs = parsePreviewRefs(cleanRef.gid, firstItems)
        val perPage = firstItems.size.takeIf { it > 0 }
        synchronized(stateLock) {
            val state = states.getOrPut(stateKey(cleanRef)) { GalleryState() }
            if (perPage != null) state.previewPerPage = perPage
            if (previewPages != null) state.previewPages = previewPages
            state.refs.putAll(refs)
        }
        val pages = (1..totalPages).map { number ->
            val ref = refs[number]
            ReaderPage(
                index = number - 1,
                pageUrl = ref?.let { buildShowPageUrl(cleanRef.gid, it.pageToken, number) },
                title = ref?.title,
            )
        }
        return AppResult.Success(
            ReaderPageList(gallery = cleanRef, pages = pages, previewPages = previewPages),
        )
    }

    override suspend fun resolvePage(
        gallery: ReaderGalleryRef,
        page: ReaderPage,
    ): AppResult<ReaderPageAddress> {
        val cleanRef = gallery.copy(token = gallery.token.trim())
        val showPageUrl = when (val resolved = resolveShowPageUrl(cleanRef, page)) {
            is AppResult.Failure -> return resolved
            is AppResult.Success -> resolved.value
        }
        val referer = source.urlBuilder.galleryDetail(cleanRef.gid, cleanRef.token)
        val html = when (
            val result = source.getText(showPageUrl, mapOf(REFERER_HEADER to referer))
        ) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.value
        }
        return when (val parsed = ShowPageParser.parse(html)) {
            is ShowPageParseResult.Image -> {
                val dto = parsed.page
                if (!isHttpUrl(dto.imageUrl)) {
                    AppResult.Failure(
                        AppError.Parse(pageType = "showpage", missingFields = listOf("image")),
                    )
                } else {
                    AppResult.Success(
                        ReaderPageAddress.Remote(
                            imageUrl = dto.imageUrl,
                            referer = showPageUrl,
                            pageUrl = showPageUrl,
                            originalImageUrl = dto.originalImageUrl?.takeIf(::isHttpUrl),
                            skipHathKey = dto.skipHathKey,
                        ),
                    )
                }
            }
            ShowPageParseResult.Loading -> AppResult.Failure(
                AppError.Parse(pageType = "showpage", missingFields = listOf("loading")),
            )
            ShowPageParseResult.QuotaExceeded -> AppResult.Failure(AppError.RateLimited())
            is ShowPageParseResult.Restricted -> AppResult.Failure(parsed.reason.toAppError())
            is ShowPageParseResult.Failure -> {
                ParseFailureRecorder.record(pageType = "showpage", missingFields = parsed.missingFields)
                AppResult.Failure(
                    AppError.Parse(
                        pageType = "showpage",
                        missingFields = parsed.missingFields,
                        detail = parsed.detail,
                    ),
                )
            }
        }
    }

    private suspend fun resolveShowPageUrl(
        gallery: ReaderGalleryRef,
        page: ReaderPage,
    ): AppResult<String> {
        ShowPageUrlParser.parse(page.pageUrl)?.let { parsed ->
            if (parsed.gid == gallery.gid && parsed.pageNumber == page.pageNumber) {
                return AppResult.Success(buildShowPageUrl(gallery.gid, parsed.pageToken, page.pageNumber))
            }
        }
        return when (val ref = findPreviewRef(gallery, page)) {
            is AppResult.Failure -> ref
            is AppResult.Success -> AppResult.Success(
                buildShowPageUrl(gallery.gid, ref.value.pageToken, page.pageNumber),
            )
        }
    }

    private suspend fun findPreviewRef(
        gallery: ReaderGalleryRef,
        page: ReaderPage,
    ): AppResult<PreviewRef> {
        val key = stateKey(gallery)
        synchronized(stateLock) { states[key]?.refs?.get(page.pageNumber) }?.let {
            return AppResult.Success(it)
        }
        val state = synchronized(stateLock) { states.getOrPut(key) { GalleryState() } }
        val knownPerPage = synchronized(stateLock) { state.previewPerPage }
        if (knownPerPage == null) {
            val items = when (val fetched = fetchPreviewPage(gallery, 0)) {
                is AppResult.Failure -> return fetched
                is AppResult.Success -> fetched.value
            }
            synchronized(stateLock) {
                state.refs.putAll(parsePreviewRefs(gallery.gid, items))
                if (items.isNotEmpty()) state.previewPerPage = items.size
            }
            synchronized(stateLock) { state.refs[page.pageNumber] }?.let {
                return AppResult.Success(it)
            }
        }
        val perPage = synchronized(stateLock) { state.previewPerPage }
            ?: return AppResult.Failure(
                AppError.Parse(pageType = "reader_page", missingFields = listOf("page_url")),
            )
        val previewIndex = (page.pageNumber - 1) / perPage
        val previewPages = synchronized(stateLock) { state.previewPages }
        if (previewPages != null && previewIndex >= previewPages) {
            return AppResult.Failure(
                AppError.Parse(pageType = "reader_page", missingFields = listOf("page_url")),
            )
        }
        val items = when (val fetched = fetchPreviewPage(gallery, previewIndex)) {
            is AppResult.Failure -> return fetched
            is AppResult.Success -> fetched.value
        }
        synchronized(stateLock) {
            state.refs.putAll(parsePreviewRefs(gallery.gid, items))
        }
        return synchronized(stateLock) { state.refs[page.pageNumber] }
            ?.let { AppResult.Success(it) }
            ?: AppResult.Failure(
                AppError.Parse(pageType = "reader_page", missingFields = listOf("page_url")),
            )
    }

    private suspend fun fetchPreviewPage(
        gallery: ReaderGalleryRef,
        previewPage: Int,
    ): AppResult<List<GalleryPreviewItem>> =
        when (
            val result = galleryRepository.getPreview(gallery.gid, gallery.token, previewPage)
        ) {
            is AppResult.Failure -> result
            is AppResult.Success -> AppResult.Success(result.value.items)
        }

    private fun parsePreviewRefs(gid: Long, items: List<GalleryPreviewItem>): Map<Int, PreviewRef> {
        val result = HashMap<Int, PreviewRef>()
        for (item in items) {
            val parsed = ShowPageUrlParser.parse(item.pageUrl) ?: continue
            if (parsed.gid != gid) continue
            if (parsed.pageNumber != item.pageNumber) continue
            result[parsed.pageNumber] = PreviewRef(
                pageToken = parsed.pageToken,
                pageNumber = parsed.pageNumber,
                title = item.title,
            )
        }
        return result
    }

    private fun buildShowPageUrl(gid: Long, pageToken: String, pageNumber: Int): String =
        source.urlBuilder.showPage(gid, pageToken, pageNumber)

    private fun isHttpUrl(raw: String): Boolean = raw.toHttpUrlOrNull() != null

    private fun stateKey(gallery: ReaderGalleryRef): String = "${gallery.gid}:${gallery.token}"

    private companion object {
        const val REFERER_HEADER = "Referer"
        const val MAX_GALLERY_STATES = 8
    }
}
