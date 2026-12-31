package com.emaki.core.testing

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.domain.gallery.ArchiveInfo
import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.gallery.GalleryComment
import com.emaki.domain.gallery.GalleryCommentsPage
import com.emaki.domain.gallery.GalleryDetail
import com.emaki.domain.gallery.GalleryListPage
import com.emaki.domain.gallery.GalleryPreview
import com.emaki.domain.gallery.GalleryPreviewItem
import com.emaki.domain.gallery.GalleryRating
import com.emaki.domain.gallery.GalleryRepository
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.gallery.GalleryTagGroup
import com.emaki.domain.gallery.GalleryTorrent
import com.emaki.domain.gallery.PageInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf

/** Deterministic gallery fixtures shared by feature and app tests. */
object FakeGalleryData {
    fun summary(
        index: Int,
        prefix: String = "画廊",
        pinned: Boolean = false,
        category: GalleryCategory = GalleryCategory.entries[(index - 1).mod(10)],
    ): GallerySummary = GallerySummary(
        gid = index.toLong(),
        token = "tok$index",
        title = "$prefix ${index.toString().padStart(2, '0')}",
        category = category,
        uploader = "@uploader$index",
        postedAt = "2026-12-21 22:10",
        pageCount = 16 + index,
        rating = 4.5,
        thumbUrl = null,
        tags = listOf("language:chinese"),
        isPinned = pinned,
    )

    const val PAGE_SIZE = 25

    fun items(
        pageIndex: Int,
        count: Int = PAGE_SIZE,
        prefix: String = "画廊",
    ): List<GallerySummary> = (1..count).map { offset ->
        summary(index = pageIndex * PAGE_SIZE + offset, prefix = prefix)
    }

    fun page(
        pageIndex: Int,
        count: Int = PAGE_SIZE,
        hasNext: Boolean = false,
        prefix: String = "画廊",
        resultCount: String? = null,
        totalPages: Int? = null,
        galleries: List<GallerySummary> = items(pageIndex, count, prefix),
    ): GalleryListPage = GalleryListPage(
        galleries = galleries,
        pagination = PageInfo(
            currentPage = pageIndex + 1,
            totalPages = totalPages ?: if (hasNext) pageIndex + 2 else pageIndex + 1,
            nextUrl = if (hasNext) "https://example.invalid/page/${pageIndex + 2}" else null,
        ),
        resultCount = resultCount,
    )

    fun tagGroups(): List<GalleryTagGroup> = listOf(
        GalleryTagGroup("female", listOf("glasses", "halo")),
        GalleryTagGroup("language", listOf("chinese")),
        GalleryTagGroup("", listOf("full color")),
    )

    fun preview(gid: Long = 1L, pages: Int = 8, itemsIncluded: Int = 4): GalleryPreview = GalleryPreview(
        items = (1..itemsIncluded).map { page ->
            GalleryPreviewItem(
                pageNumber = page,
                pageUrl = "https://example.invalid/g/$gid/$page",
                imageUrl = "",
                width = 1280,
                height = 1800,
            )
        },
        pagination = PageInfo(currentPage = 1, totalPages = pages),
    )

    fun comments(count: Int = 2): List<GalleryComment> = (1..count).map { index ->
        GalleryComment(
            id = index.toLong(),
            user = "user$index",
            postedAt = "2026-12-21 22:10",
            contentHtml = "<p>评论内容 $index</p>",
            contentText = "评论内容 $index",
            score = index * 10,
        )
    }

    fun detail(
        gid: Long = 1L,
        token: String = "tok1",
        title: String = "画廊 01",
        titleJpn: String? = "画廊 01 JP",
        category: GalleryCategory = GalleryCategory.DOUJINSHI,
        uploader: String? = "@uploader1",
        postedAt: String? = "2026-12-21 22:10",
        parentUrl: String? = null,
        language: String? = "Chinese",
        fileSize: String? = "38.2 MB",
        pageCount: Int? = 24,
        favoriteCount: Int? = 1_204,
        rating: Double? = 4.6,
        ratingCount: Int? = 128,
        isFavorited: Boolean = false,
        favoriteName: String? = null,
        thumbUrl: String? = null,
        tags: List<GalleryTagGroup> = tagGroups(),
        previewPages: Int? = 8,
        preview: GalleryPreview? = preview(gid, previewPages ?: 8),
        comments: List<GalleryComment> = comments(2),
        commentsHasMore: Boolean = false,
    ): GalleryDetail = GalleryDetail(
        gid = gid,
        token = token,
        title = title,
        titleJpn = titleJpn,
        category = category,
        uploader = uploader,
        postedAt = postedAt,
        parentUrl = parentUrl,
        language = language,
        fileSize = fileSize,
        pageCount = pageCount,
        favoriteCount = favoriteCount,
        rating = rating,
        ratingCount = ratingCount,
        isFavorited = isFavorited,
        favoriteName = favoriteName,
        thumbUrl = thumbUrl,
        tags = tags,
        previewPages = previewPages,
        preview = preview,
        comments = comments,
        commentsHasMore = commentsHasMore,
    )
}

class FakeGalleryRepository(
    private val homeHandler: suspend (Int) -> AppResult<GalleryListPage> = { page ->
        AppResult.Success(FakeGalleryData.page(page))
    },
    private val popularHandler: suspend (Int) -> AppResult<GalleryListPage> = { page ->
        AppResult.Success(FakeGalleryData.page(page, prefix = "热门"))
    },
) : GalleryRepository {
    val homeRequests = mutableListOf<Int>()
    val popularRequests = mutableListOf<Int>()
    val nextPageRequests = mutableListOf<String>()

    var onHome: suspend (Int) -> AppResult<GalleryListPage> = homeHandler
    var onPopular: suspend (Int) -> AppResult<GalleryListPage> = popularHandler
    var onCachedDetail: suspend (Long) -> GalleryDetail? = { null }
    var onDetail: suspend (Long, String, Boolean) -> AppResult<GalleryDetail> = { _, _, _ ->
        AppResult.Failure(AppError.Parse(pageType = "fake"))
    }
    var onPreview: suspend (Long, String, Int) -> AppResult<GalleryPreview> = { _, _, _ ->
        AppResult.Failure(AppError.Parse(pageType = "fake"))
    }
    var onRate: suspend (Long, String, Int) -> AppResult<GalleryRating> = { _, _, _ ->
        AppResult.Failure(AppError.Parse(pageType = "fake"))
    }
    var onTorrents: suspend (Long, String) -> AppResult<List<GalleryTorrent>> = { _, _ ->
        AppResult.Success(emptyList())
    }
    var onArchive: suspend (Long, String) -> AppResult<ArchiveInfo> = { _, _ ->
        AppResult.Success(ArchiveInfo())
    }
    val detailRequests = mutableListOf<Triple<Long, String, Boolean>>()
    val previewRequests = mutableListOf<Triple<Long, String, Int>>()
    val rateRequests = mutableListOf<Triple<Long, String, Int>>()
    val torrentRequests = mutableListOf<Pair<Long, String>>()
    val archiveRequests = mutableListOf<Pair<Long, String>>()
    val cachedDetailUpdates = mutableListOf<GalleryDetail>()

    override suspend fun getHome(page: Int): AppResult<GalleryListPage> {
        homeRequests += page
        return onHome(page)
    }

    override suspend fun getNextPage(nextUrl: String): AppResult<GalleryListPage> {
        nextPageRequests += nextUrl
        val pathPage = Regex("/page/(\\d+)").find(nextUrl)
            ?.groupValues
            ?.get(1)
            ?.toIntOrNull()
            ?.minus(1)
            ?.coerceAtLeast(0)
        return getHome(pathPage ?: homeRequests.size)
    }

    override suspend fun getPopular(page: Int): AppResult<GalleryListPage> {
        popularRequests += page
        return onPopular(page)
    }

    override fun observeCachedSummaries(limit: Int): Flow<List<GallerySummary>> = flowOf(emptyList())

    override fun observeCachedDetail(gid: Long): Flow<GalleryDetail?> = flow {
        emit(onCachedDetail(gid))
    }

    override suspend fun cachedDetail(gid: Long): AppResult<GalleryDetail?> =
        AppResult.Success(onCachedDetail(gid))

    override suspend fun getDetail(
        gid: Long,
        token: String,
        forceRefresh: Boolean,
    ): AppResult<GalleryDetail> {
        detailRequests += Triple(gid, token, forceRefresh)
        return onDetail(gid, token, forceRefresh)
    }

    override suspend fun updateCachedDetail(detail: GalleryDetail): AppResult<Unit> {
        cachedDetailUpdates += detail
        return AppResult.Success(Unit)
    }

    override suspend fun getPreview(
        gid: Long,
        token: String,
        previewPage: Int,
    ): AppResult<GalleryPreview> {
        previewRequests += Triple(gid, token, previewPage)
        return onPreview(gid, token, previewPage)
    }

    override suspend fun getComments(
        gid: Long,
        token: String,
        allComments: Boolean,
    ): AppResult<GalleryCommentsPage> = AppResult.Failure(AppError.Parse(pageType = "fake"))

    override suspend fun rateGallery(
        gid: Long,
        token: String,
        rating: Int,
    ): AppResult<GalleryRating> {
        rateRequests += Triple(gid, token, rating)
        return onRate(gid, token, rating)
    }

    override suspend fun getTorrents(gid: Long, token: String): AppResult<List<GalleryTorrent>> {
        torrentRequests += gid to token
        return onTorrents(gid, token)
    }

    override suspend fun getArchiveInfo(gid: Long, token: String): AppResult<ArchiveInfo> {
        archiveRequests += gid to token
        return onArchive(gid, token)
    }
}
