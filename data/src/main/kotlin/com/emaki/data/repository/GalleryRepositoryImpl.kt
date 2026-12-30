package com.emaki.data.repository

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.common.result.NetworkFailureKind
import com.emaki.core.common.time.Clock
import com.emaki.core.common.time.SystemClock
import com.emaki.core.database.dao.GalleryDetailDao
import com.emaki.core.database.dao.GallerySummaryDao
import com.emaki.core.parser.ArchiveTorrentParser
import com.emaki.core.parser.DailyEventParser
import com.emaki.core.parser.GalleryCommentsParser
import com.emaki.core.parser.GalleryDetailParser
import com.emaki.core.parser.GalleryListParser
import com.emaki.core.parser.GalleryPreviewParser
import com.emaki.core.parser.ParseResult
import com.emaki.data.mapper.toDetailEntity
import com.emaki.data.mapper.toDomain
import com.emaki.data.mapper.toSummaryEntity
import com.emaki.data.remote.SiteContentSource
import com.emaki.data.remote.loadApiCredentials
import com.emaki.data.remote.toAppError
import com.emaki.data.support.storageCall
import com.emaki.data.support.tryCacheWrite
import com.emaki.domain.event.DailyEventNotifier
import com.emaki.domain.gallery.ArchiveInfo
import com.emaki.domain.gallery.ArchiveOption
import com.emaki.domain.gallery.ArchiveOptionKind
import com.emaki.domain.gallery.GalleryCommentsPage
import com.emaki.domain.gallery.GalleryDetail
import com.emaki.domain.gallery.GalleryListPage
import com.emaki.domain.gallery.GalleryPreview
import com.emaki.domain.gallery.GalleryRating
import com.emaki.domain.gallery.GalleryRepository
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.gallery.GalleryTorrent
import com.emaki.domain.gallery.PageInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

class GalleryRepositoryImpl(
    private val source: SiteContentSource,
    private val summaryDao: GallerySummaryDao,
    private val detailDao: GalleryDetailDao,
    private val clock: Clock = SystemClock,
    private val detailTtlMillis: Long = DEFAULT_DETAIL_TTL_MILLIS,
    private val blockedUploaders: suspend () -> Set<String> = { emptySet() },
    private val dailyEvents: DailyEventNotifier = DailyEventNotifier(),
) : GalleryRepository {
    init {
        require(detailTtlMillis >= 0) { "detailTtlMillis must be >= 0" }
    }

    override fun observeCachedSummaries(limit: Int): Flow<List<GallerySummary>> =
        summaryDao.observePage(limit, 0).map { rows -> rows.map { it.toDomain() } }

    override fun observeCachedDetail(gid: Long): Flow<GalleryDetail?> =
        detailDao.observeByGid(gid).map { it?.toDomain() }

    override suspend fun cachedDetail(gid: Long): AppResult<GalleryDetail?> =
        storageCall { detailDao.getByGid(gid)?.toDomain() }

    override suspend fun getHome(page: Int): AppResult<GalleryListPage> {
        require(page >= 0) { "page must be >= 0" }
        return loadGalleryList(source.urlBuilder.home(page), page)
    }

    override suspend fun getNextPage(nextUrl: String): AppResult<GalleryListPage> {
        val url = resolveSitePageUrl(source.urlBuilder.home(), nextUrl)
            ?: return AppResult.Failure(AppError.Network(NetworkFailureKind.INVALID_URL))
        return loadGalleryList(url, page = 0)
    }

    override suspend fun getPopular(page: Int): AppResult<GalleryListPage> {
        require(page >= 0) { "page must be >= 0" }
        return loadGalleryList(source.urlBuilder.popular(page), page)
    }

    private suspend fun loadGalleryList(url: String, page: Int): AppResult<GalleryListPage> {
        val html = when (val content = source.getText(url)) {
            is AppResult.Failure -> return content
            is AppResult.Success -> content.value
        }
        return when (val parsed = GalleryListParser.parse(html)) {
            is ParseResult.Success -> {
                val blocked = runCatching { blockedUploaders() }.getOrDefault(emptySet())
                val parsedDomain = parsed.value.toDomain()
                val domain = if (blocked.isEmpty()) {
                    parsedDomain
                } else {
                    parsedDomain.copy(
                        galleries = parsedDomain.galleries.filterNot { it.uploader in blocked },
                    )
                }
                val now = clock.nowEpochMillis()
                tryCacheWrite {
                    summaryDao.upsertAll(domain.galleries.map { it.toSummaryEntity(now) })
                }
                AppResult.Success(domain)
            }
            ParseResult.Empty -> AppResult.Success(
                GalleryListPage(
                    galleries = emptyList(),
                    pagination = PageInfo(currentPage = page),
                ),
            )
            is ParseResult.Restricted -> AppResult.Failure(parsed.toAppError())
            is ParseResult.Failure -> AppResult.Failure(parsed.toAppError())
        }
    }

    override suspend fun updateCachedDetail(detail: GalleryDetail): AppResult<Unit> =
        storageCall { detailDao.upsert(detail.toDetailEntity(clock.nowEpochMillis())) }

    override suspend fun getDetail(
        gid: Long,
        token: String,
        forceRefresh: Boolean,
    ): AppResult<GalleryDetail> {
        val now = clock.nowEpochMillis()
        if (!forceRefresh) {
            val cached = runCatching { detailDao.getByGid(gid) }.getOrNull()
            if (cached != null && isFresh(cached.cachedAt, now)) {
                return AppResult.Success(cached.toDomain())
            }
        }
        val url = source.urlBuilder.galleryDetail(gid, token)
        val html = when (val content = source.getText(url)) {
            is AppResult.Failure -> return content
            is AppResult.Success -> content.value
        }
        return when (val parsed = GalleryDetailParser.parse(html)) {
            is ParseResult.Success -> {
                DailyEventParser.parse(html)?.let { dailyEvents.publish(it.toDomain()) }
                val commentsPage = when (val comments = GalleryCommentsParser.parse(html)) {
                    is ParseResult.Success -> comments.value.toDomain()
                    else -> GalleryCommentsPage(comments = emptyList(), hasMore = false)
                }
                val detail = parsed.value.toDomain(
                    comments = commentsPage.comments,
                    commentsHasMore = commentsPage.hasMore,
                )
                tryCacheWrite { detailDao.upsert(detail.toDetailEntity(now)) }
                AppResult.Success(detail)
            }
            ParseResult.Empty -> AppResult.Failure(
                AppError.Parse(pageType = "gallery_detail", missingFields = listOf("gallery")),
            )
            is ParseResult.Restricted -> AppResult.Failure(parsed.toAppError())
            is ParseResult.Failure -> AppResult.Failure(parsed.toAppError())
        }
    }

    override suspend fun getPreview(
        gid: Long,
        token: String,
        previewPage: Int,
    ): AppResult<GalleryPreview> {
        require(previewPage >= 0) { "previewPage must be >= 0" }
        val url = source.urlBuilder.galleryDetail(gid, token, previewPage = previewPage)
        val html = when (val content = source.getText(url)) {
            is AppResult.Failure -> return content
            is AppResult.Success -> content.value
        }
        return when (val parsed = GalleryPreviewParser.parse(html)) {
            is ParseResult.Success -> AppResult.Success(parsed.value.toDomain())
            ParseResult.Empty -> AppResult.Success(GalleryPreview(items = emptyList()))
            is ParseResult.Restricted -> AppResult.Failure(parsed.toAppError())
            is ParseResult.Failure -> AppResult.Failure(parsed.toAppError())
        }
    }

    override suspend fun getComments(
        gid: Long,
        token: String,
        allComments: Boolean,
    ): AppResult<GalleryCommentsPage> {
        val url = source.urlBuilder.galleryDetail(gid, token, allComments = allComments)
        val html = when (val content = source.getText(url)) {
            is AppResult.Failure -> return content
            is AppResult.Success -> content.value
        }
        return when (val parsed = GalleryCommentsParser.parse(html)) {
            is ParseResult.Success -> AppResult.Success(parsed.value.toDomain())
            ParseResult.Empty -> AppResult.Success(GalleryCommentsPage(comments = emptyList(), hasMore = false))
            is ParseResult.Restricted -> AppResult.Failure(parsed.toAppError())
            is ParseResult.Failure -> AppResult.Failure(parsed.toAppError())
        }
    }

    override suspend fun rateGallery(
        gid: Long,
        token: String,
        rating: Int,
    ): AppResult<GalleryRating> {
        if (gid <= 0 || rating !in 1..10) {
            return AppResult.Failure(AppError.Parse(pageType = "rating", missingFields = listOf("rating")))
        }
        if (!source.isSignedIn()) {
            return AppResult.Failure(AppError.AuthRequired(reason = "rating"))
        }
        val cleanToken = token.trim()
        if (cleanToken.isEmpty()) {
            return AppResult.Failure(AppError.Parse(pageType = "rating", missingFields = listOf("token")))
        }
        val credentials = when (
            val loaded = source.loadApiCredentials(gid, cleanToken, pageType = "rating")
        ) {
            is AppResult.Failure -> return loaded
            is AppResult.Success -> loaded.value
        }
        val body = buildJsonObject {
            put("method", "rategallery")
            put("apiuid", credentials.uid)
            put("apikey", credentials.key)
            put("gid", gid)
            put("token", cleanToken)
            put("rating", rating)
        }.toString()
        val responseText = when (val response = source.postJsonText(source.apiUrl, body)) {
            is AppResult.Failure -> return response
            is AppResult.Success -> response.value
        }
        return parseRatingResponse(responseText)
    }

    override suspend fun getTorrents(gid: Long, token: String): AppResult<List<GalleryTorrent>> {
        val cleanToken = token.trim()
        if (gid <= 0 || cleanToken.isEmpty()) {
            return AppResult.Failure(
                AppError.Parse(pageType = "gallery_torrents", missingFields = listOf("token")),
            )
        }
        val html = when (val content = source.getText(source.urlBuilder.torrents(gid, cleanToken))) {
            is AppResult.Failure -> return content
            is AppResult.Success -> content.value
        }
        return when (val parsed = ArchiveTorrentParser.parseTorrents(html)) {
            is ParseResult.Success -> AppResult.Success(
                parsed.value.torrents.map { torrent ->
                    GalleryTorrent(
                        title = torrent.title,
                        torrentUrl = torrent.torrentUrl,
                        magnetUrl = torrent.magnetUrl,
                        postedAt = torrent.postedAt,
                        size = torrent.size,
                        seeds = torrent.seeds,
                        peers = torrent.peers,
                        downloads = torrent.downloads,
                        uploader = torrent.uploader,
                        isOutdated = torrent.isOutdated,
                        gtid = torrent.gtid,
                    )
                },
            )
            ParseResult.Empty -> AppResult.Success(emptyList())
            is ParseResult.Restricted -> AppResult.Failure(parsed.toAppError())
            is ParseResult.Failure -> AppResult.Failure(parsed.toAppError())
        }
    }

    override suspend fun getArchiveInfo(gid: Long, token: String): AppResult<ArchiveInfo> {
        val cleanToken = token.trim()
        if (gid <= 0 || cleanToken.isEmpty()) {
            return AppResult.Failure(
                AppError.Parse(pageType = "archive", missingFields = listOf("token")),
            )
        }
        val html = when (val content = source.getText(source.urlBuilder.archive(gid, cleanToken))) {
            is AppResult.Failure -> return content
            is AppResult.Success -> content.value
        }
        return when (val parsed = ArchiveTorrentParser.parseArchive(html)) {
            is ParseResult.Success -> {
                val page = parsed.value
                val directOptions = page.directOptions.map { option ->
                    ArchiveOption(
                        key = option.type.dltype,
                        label = option.label?.takeIf { it.isNotBlank() } ?: option.type.dltype,
                        size = option.size,
                        cost = option.cost,
                        kind = ArchiveOptionKind.DIRECT,
                    )
                }
                val hathOptions = page.hathOptions.map { option ->
                    ArchiveOption(
                        key = option.resolutionKey?.takeIf { it.isNotBlank() } ?: option.label,
                        label = option.label,
                        size = option.size,
                        cost = option.cost,
                        enabled = option.enabled,
                        kind = ArchiveOptionKind.HATH,
                    )
                }
                AppResult.Success(
                    ArchiveInfo(
                        gp = page.gp,
                        credits = page.credits,
                        options = directOptions + hathOptions,
                    ),
                )
            }
            ParseResult.Empty -> AppResult.Success(ArchiveInfo())
            is ParseResult.Restricted -> AppResult.Failure(parsed.toAppError())
            is ParseResult.Failure -> AppResult.Failure(parsed.toAppError())
        }
    }

    private fun parseRatingResponse(body: String): AppResult<GalleryRating> {
        val root = try {
            Json.parseToJsonElement(body)
        } catch (e: Exception) {
            return AppResult.Failure(AppError.Parse(pageType = "rating", missingFields = listOf("json")))
        }
        val obj = root as? JsonObject
            ?: return AppResult.Failure(AppError.Parse(pageType = "rating", missingFields = listOf("json")))
        val error = (obj["error"] as? JsonPrimitive)?.contentOrNull
        if (!error.isNullOrBlank()) {
            val message = error.lowercase()
            return if (message.contains("log") || message.contains("api") || message.contains("key")) {
                AppResult.Failure(AppError.AuthRequired(reason = "rating"))
            } else {
                AppResult.Failure(AppError.Parse(pageType = "rating", missingFields = listOf("error")))
            }
        }
        val average = (obj["rating_avg"] as? JsonPrimitive)?.doubleOrNull
            ?: return AppResult.Failure(AppError.Parse(pageType = "rating", missingFields = listOf("rating_avg")))
        val count = (obj["rating_cnt"] as? JsonPrimitive)?.intOrNull
            ?: return AppResult.Failure(AppError.Parse(pageType = "rating", missingFields = listOf("rating_cnt")))
        return AppResult.Success(GalleryRating(rating = average, ratingCount = count))
    }

    private fun isFresh(cachedAt: Long, now: Long): Boolean =
        now >= cachedAt && now - cachedAt <= detailTtlMillis

    companion object {
        const val DEFAULT_DETAIL_TTL_MILLIS: Long = 10 * 60_000L
    }
}
