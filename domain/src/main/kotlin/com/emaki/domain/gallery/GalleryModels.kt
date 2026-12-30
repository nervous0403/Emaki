package com.emaki.domain.gallery

import com.emaki.core.common.result.AppResult
import kotlinx.coroutines.flow.Flow

enum class GalleryCategory {
    DOUJINSHI,
    MANGA,
    ARTIST_CG,
    GAME_CG,
    WESTERN,
    NON_H,
    IMAGE_SET,
    COSPLAY,
    ASIAN_PORN,
    MISC,
    UNKNOWN,
}

data class PageInfo(
    val currentPage: Int? = null,
    val totalPages: Int? = null,
    val nextUrl: String? = null,
    val prevUrl: String? = null,
) {
    val hasNext: Boolean get() = !nextUrl.isNullOrBlank()
    val isLastPage: Boolean get() = !hasNext
}

data class GallerySummary(
    val gid: Long,
    val token: String,
    val title: String,
    val category: GalleryCategory = GalleryCategory.UNKNOWN,
    val uploader: String? = null,
    val postedAt: String? = null,
    val pageCount: Int? = null,
    val rating: Double? = null,
    val thumbUrl: String? = null,
    val thumbWidth: Int? = null,
    val thumbHeight: Int? = null,
    val tags: List<String> = emptyList(),
    val isPinned: Boolean = false,
)

data class GalleryListPage(
    val galleries: List<GallerySummary>,
    val pagination: PageInfo = PageInfo(),
    val resultCount: String? = null,
)

data class GalleryTagGroup(
    val namespace: String,
    val tags: List<String>,
)

data class GalleryPreviewItem(
    val pageNumber: Int,
    val pageUrl: String,
    val imageUrl: String,
    val width: Int = 0,
    val height: Int = 0,
    val xOffset: Int = 0,
    val yOffset: Int = 0,
    val title: String? = null,
)

enum class GalleryPreviewMode {
    NORMAL,
    LARGE,
}

data class GalleryPreview(
    val items: List<GalleryPreviewItem>,
    val mode: GalleryPreviewMode = GalleryPreviewMode.NORMAL,
    val pagination: PageInfo = PageInfo(),
)

data class GalleryComment(
    val id: Long,
    val user: String,
    val postedAt: String,
    val postedAtMillis: Long? = null,
    val contentHtml: String,
    val contentText: String,
    val score: Int = 0,
    val isUploaderComment: Boolean = false,
    val voteUpAble: Boolean = false,
    val voteUpEd: Boolean = false,
    val voteDownAble: Boolean = false,
    val voteDownEd: Boolean = false,
    val voteState: String? = null,
    val editable: Boolean = false,
    val lastEditedAt: String? = null,
    val lastEditedAtMillis: Long? = null,
)

data class GalleryCommentsPage(
    val comments: List<GalleryComment>,
    val hasMore: Boolean = false,
)

data class GalleryDetail(
    val gid: Long,
    val token: String,
    val title: String,
    val titleJpn: String? = null,
    val category: GalleryCategory = GalleryCategory.UNKNOWN,
    val uploader: String? = null,
    val postedAt: String? = null,
    val parentUrl: String? = null,
    val visible: String? = null,
    val language: String? = null,
    val fileSize: String? = null,
    val pageCount: Int? = null,
    val favoriteCount: Int? = null,
    val rating: Double? = null,
    val ratingCount: Int? = null,
    val isFavorited: Boolean = false,
    val favoriteName: String? = null,
    val thumbUrl: String? = null,
    val tags: List<GalleryTagGroup> = emptyList(),
    val previewPages: Int? = null,
    val preview: GalleryPreview? = null,
    val comments: List<GalleryComment> = emptyList(),
    val commentsHasMore: Boolean = false,
    val apiUid: Long? = null,
    val apiKey: String? = null,
) {
    val simpleTags: List<String>
        get() = tags.flatMap { group -> group.tags.map { "${group.namespace}:$it" } }
}

data class GalleryRating(
    val rating: Double,
    val ratingCount: Int,
)

data class GalleryCommentVote(
    val commentId: Long,
    val score: Int,
    val vote: Int,
)

data class GalleryTorrent(
    val title: String,
    val torrentUrl: String,
    val magnetUrl: String? = null,
    val postedAt: String? = null,
    val size: String? = null,
    val seeds: Int? = null,
    val peers: Int? = null,
    val downloads: Int? = null,
    val uploader: String? = null,
    val isOutdated: Boolean = false,
    val gtid: Long? = null,
)

enum class ArchiveOptionKind {
    /** Direct site archive request (`dltype=org|res`). */
    DIRECT,
    /** H@H downloader request (`hathdl_xres=<resolution>`). */
    HATH,
}

data class ArchiveOption(
    /** `org`/`res` for direct downloads or the resolution key for H@H options. */
    val key: String,
    val label: String,
    val size: String? = null,
    val cost: String? = null,
    val enabled: Boolean = true,
    val kind: ArchiveOptionKind = ArchiveOptionKind.DIRECT,
)

data class ArchiveInfo(
    val gp: Long? = null,
    val credits: Long? = null,
    val options: List<ArchiveOption> = emptyList(),
)

/**
 * Gallery list/detail data boundary. List reads always return the refreshed page; cached cards
 * are exposed separately through [observeCachedSummaries] so screens can render cache first and
 * keep it when a refresh fails.
 */
interface GalleryRepository {
    fun observeCachedSummaries(limit: Int = 50): Flow<List<GallerySummary>>

    fun observeCachedDetail(gid: Long): Flow<GalleryDetail?>

    suspend fun cachedDetail(gid: Long): AppResult<GalleryDetail?>

    suspend fun getHome(page: Int = 0): AppResult<GalleryListPage>

    /** Loads the next list page from the site-provided pagination URL (cursor links such as `?next=<gid>`). */
    suspend fun getNextPage(nextUrl: String): AppResult<GalleryListPage>

    suspend fun getPopular(page: Int = 0): AppResult<GalleryListPage>

    /**
     * Returns cached detail while it is younger than the configured TTL unless [forceRefresh]
     * is set; a failed refresh keeps the cache and returns a retryable error where applicable.
     */
    suspend fun getDetail(
        gid: Long,
        token: String,
        forceRefresh: Boolean = false,
    ): AppResult<GalleryDetail>

    /** Persists a locally-updated detail (favorite/rating changes) back into the detail cache. */
    suspend fun updateCachedDetail(detail: GalleryDetail): AppResult<Unit>

    suspend fun getPreview(
        gid: Long,
        token: String,
        previewPage: Int = 0,
    ): AppResult<GalleryPreview>

    suspend fun getComments(
        gid: Long,
        token: String,
        allComments: Boolean = true,
    ): AppResult<GalleryCommentsPage>

    /** Submits a 1..10 rating half-step score using the live detail page API credentials. */
    suspend fun rateGallery(
        gid: Long,
        token: String,
        rating: Int,
    ): AppResult<GalleryRating>

    suspend fun getTorrents(gid: Long, token: String): AppResult<List<GalleryTorrent>>

    suspend fun getArchiveInfo(gid: Long, token: String): AppResult<ArchiveInfo>
}

/** Comment page operations: load all, post/edit through the detail form, and API voting. */
interface GalleryCommentsRepository {
    suspend fun loadComments(gid: Long, token: String): AppResult<GalleryCommentsPage>

    suspend fun submitComment(
        gid: Long,
        token: String,
        text: String,
        editCommentId: Long? = null,
    ): AppResult<GalleryCommentsPage>

    suspend fun loadEditableComment(gid: Long, token: String, commentId: Long): AppResult<String>

    suspend fun voteComment(
        gid: Long,
        token: String,
        commentId: Long,
        vote: Int,
    ): AppResult<GalleryCommentVote>
}
