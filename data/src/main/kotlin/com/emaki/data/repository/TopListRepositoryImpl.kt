package com.emaki.data.repository

import com.emaki.core.common.result.AppResult
import com.emaki.core.common.time.Clock
import com.emaki.core.common.time.SystemClock
import com.emaki.core.database.dao.GallerySummaryDao
import com.emaki.core.parser.ParseResult
import com.emaki.core.parser.TopListParser
import com.emaki.data.mapper.toDomain
import com.emaki.data.mapper.toSummaryEntity
import com.emaki.data.remote.SiteContentSource
import com.emaki.data.remote.toAppError
import com.emaki.data.support.tryCacheWrite
import com.emaki.domain.toplist.TopListGalleryPage
import com.emaki.domain.toplist.TopListOverview
import com.emaki.domain.toplist.TopListRepository

class TopListRepositoryImpl(
    private val source: SiteContentSource,
    private val summaryDao: GallerySummaryDao,
    private val clock: Clock = SystemClock,
) : TopListRepository {
    override suspend fun getOverview(): AppResult<TopListOverview> {
        val html = when (val content = source.getText(source.urlBuilder.topLists())) {
            is AppResult.Failure -> return content
            is AppResult.Success -> content.value
        }
        return when (val parsed = TopListParser.parse(html)) {
            is ParseResult.Success -> AppResult.Success(parsed.value.toDomain())
            ParseResult.Empty -> AppResult.Success(TopListOverview(boards = emptyList()))
            is ParseResult.Restricted -> AppResult.Failure(parsed.toAppError())
            is ParseResult.Failure -> AppResult.Failure(parsed.toAppError())
        }
    }

    override suspend fun getRankedGalleries(topListId: Int, page: Int): AppResult<TopListGalleryPage> {
        val html = when (val content = source.getText(source.urlBuilder.topList(topListId, page))) {
            is AppResult.Failure -> return content
            is AppResult.Success -> content.value
        }
        return when (val parsed = TopListParser.parseRankedGalleries(html)) {
            is ParseResult.Success -> {
                val domain = parsed.value.toDomain()
                val now = clock.nowEpochMillis()
                tryCacheWrite {
                    summaryDao.upsertAll(domain.rankings.map { it.gallery.toSummaryEntity(now) })
                }
                AppResult.Success(domain)
            }
            ParseResult.Empty -> AppResult.Success(TopListGalleryPage(rankings = emptyList()))
            is ParseResult.Restricted -> AppResult.Failure(parsed.toAppError())
            is ParseResult.Failure -> AppResult.Failure(parsed.toAppError())
        }
    }
}
