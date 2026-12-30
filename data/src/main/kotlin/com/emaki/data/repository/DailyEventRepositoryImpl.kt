package com.emaki.data.repository

import com.emaki.core.common.result.AppResult
import com.emaki.core.parser.DailyEventDto
import com.emaki.core.parser.DailyEventParser
import com.emaki.data.remote.SiteContentSource
import com.emaki.domain.event.DailyEvent
import com.emaki.domain.event.DailyEventNotifier
import com.emaki.domain.event.DailyEventRepository

class DailyEventRepositoryImpl(
    private val source: SiteContentSource,
    private val notifier: DailyEventNotifier,
    private val newsUrl: String = DEFAULT_NEWS_URL,
) : DailyEventRepository {
    override suspend fun fetchNewsEvent(): AppResult<DailyEvent?> {
        if (!source.isSignedIn()) return AppResult.Success(null)
        val html = when (val result = source.getText(newsUrl)) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.value
        }
        val event = DailyEventParser.parse(html)?.toDomain() ?: return AppResult.Success(null)
        notifier.publish(event)
        return AppResult.Success(event)
    }

    private companion object {
        const val DEFAULT_NEWS_URL = "https://e-hentai.org/news.php"
    }
}

internal fun DailyEventDto.toDomain(): DailyEvent = DailyEvent(
    message = message,
    exp = exp,
    credits = credits,
)
