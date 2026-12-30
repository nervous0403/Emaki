package com.emaki.data.repository

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.common.time.Clock
import com.emaki.core.common.time.SystemClock
import com.emaki.core.database.dao.GallerySummaryDao
import com.emaki.core.database.dao.SubscriptionDao
import com.emaki.core.parser.GallerySearchQuery
import com.emaki.core.parser.ParseResult
import com.emaki.core.parser.SubscriptionForms
import com.emaki.core.parser.SubscriptionsParser
import com.emaki.core.parser.UserTagsParser
import com.emaki.data.mapper.toDomain
import com.emaki.data.mapper.toEntity
import com.emaki.data.mapper.toSubscriptionTag
import com.emaki.data.mapper.toSummaryEntity
import com.emaki.data.remote.SiteContentSource
import com.emaki.data.remote.toAppError
import com.emaki.data.support.storageCall
import com.emaki.data.support.tryCacheWrite
import com.emaki.domain.gallery.PageInfo
import com.emaki.domain.library.SubscriptionTag
import com.emaki.domain.library.SubscriptionTagRules
import com.emaki.domain.library.SubscriptionsPage
import com.emaki.domain.library.SubscriptionsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SubscriptionsRepositoryImpl(
    private val source: SiteContentSource,
    private val subscriptionDao: SubscriptionDao,
    private val summaryDao: GallerySummaryDao,
    private val clock: Clock = SystemClock,
) : SubscriptionsRepository {
    override fun observeTags(): Flow<List<SubscriptionTag>> =
        subscriptionDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun refreshTags(): AppResult<List<SubscriptionTag>> {
        val html = when (val content = source.getText(source.urlBuilder.myTags())) {
            is AppResult.Failure -> return content
            is AppResult.Success -> content.value
        }
        return parseWatchedMirror(html)
    }

    override suspend fun addWatchedTag(tagName: String): AppResult<List<SubscriptionTag>> {
        val clean = SubscriptionTagRules.normalizeName(tagName)
        if (!SubscriptionTagRules.isValidName(clean)) {
            return AppResult.Failure(AppError.Parse(pageType = PAGE_TYPE, missingFields = listOf("tag")))
        }
        if (!source.isSignedIn()) {
            return AppResult.Failure(AppError.AuthRequired(reason = "subscription"))
        }
        val html = when (
            val result = source.postFormText(
                source.urlBuilder.myTags(),
                SubscriptionForms.addWatchedTag(clean),
            )
        ) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.value
        }
        return parseWatchedMirror(html)
    }

    override suspend fun removeWatchedTag(tag: SubscriptionTag): AppResult<List<SubscriptionTag>> {
        val siteTagId = tag.siteTagId
        if (siteTagId == null || siteTagId <= 0) {
            return AppResult.Failure(AppError.Parse(pageType = PAGE_TYPE, missingFields = listOf("tag_id")))
        }
        if (!source.isSignedIn()) {
            return AppResult.Failure(AppError.AuthRequired(reason = "subscription"))
        }
        val html = when (
            val result = source.postFormText(
                source.urlBuilder.myTags(),
                SubscriptionForms.removeTag(siteTagId, tag.weight),
            )
        ) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.value
        }
        return parseWatchedMirror(html)
    }

    private suspend fun parseWatchedMirror(html: String): AppResult<List<SubscriptionTag>> =
        when (val parsed = UserTagsParser.parse(html)) {
            is ParseResult.Success -> {
                val now = clock.nowEpochMillis()
                val watched = parsed.value.tags
                    .filter { it.watched }
                    .map { it.toSubscriptionTag(now) }
                    .sortedWith(
                        compareByDescending<SubscriptionTag> { it.weight }
                            .thenBy { it.namespace }
                            .thenBy { it.tag },
                    )
                replaceMirror(watched)
            }
            ParseResult.Empty -> replaceMirror(emptyList())
            is ParseResult.Restricted -> AppResult.Failure(parsed.toAppError())
            is ParseResult.Failure -> AppResult.Failure(parsed.toAppError())
        }

    private suspend fun replaceMirror(tags: List<SubscriptionTag>): AppResult<List<SubscriptionTag>> =
        when (val saved = storageCall { subscriptionDao.replaceAll(tags.map { it.toEntity() }) }) {
            is AppResult.Failure -> saved
            is AppResult.Success -> AppResult.Success(tags)
        }

    override suspend fun refreshWatched(page: Int): AppResult<SubscriptionsPage> {
        require(page >= 0) { "page must be >= 0" }
        val url = source.urlBuilder.watched(GallerySearchQuery(page = page))
        val html = when (val content = source.getText(url)) {
            is AppResult.Failure -> return content
            is AppResult.Success -> content.value
        }
        return when (val parsed = SubscriptionsParser.parse(html)) {
            is ParseResult.Success -> {
                val domain = parsed.value.toDomain()
                val now = clock.nowEpochMillis()
                tryCacheWrite {
                    summaryDao.upsertAll(domain.galleries.map { it.toSummaryEntity(now) })
                }
                AppResult.Success(domain)
            }
            ParseResult.Empty -> AppResult.Success(
                SubscriptionsPage(
                    galleries = emptyList(),
                    pagination = PageInfo(currentPage = page),
                ),
            )
            is ParseResult.Restricted -> AppResult.Failure(parsed.toAppError())
            is ParseResult.Failure -> AppResult.Failure(parsed.toAppError())
        }
    }

    private companion object {
        const val PAGE_TYPE = "subscription"
    }
}
