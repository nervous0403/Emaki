package com.emaki.core.testing

import com.emaki.core.common.result.AppResult
import com.emaki.domain.gallery.PageInfo
import com.emaki.domain.library.SubscriptionTag
import com.emaki.domain.library.SubscriptionsPage
import com.emaki.domain.library.SubscriptionsRepository
import com.emaki.domain.toplist.TopListBoard
import com.emaki.domain.toplist.TopListCategory
import com.emaki.domain.toplist.TopListEntry
import com.emaki.domain.toplist.TopListGalleryPage
import com.emaki.domain.toplist.TopListOverview
import com.emaki.domain.toplist.TopListPeriod
import com.emaki.domain.toplist.TopListRankedGallery
import com.emaki.domain.toplist.TopListRepository
import com.emaki.domain.toplist.topListBoardId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

class FakeSubscriptionsRepository(
    initialTags: List<SubscriptionTag> = emptyList(),
    var refreshTagsHandler: suspend () -> AppResult<List<SubscriptionTag>> = {
        AppResult.Success(emptyList())
    },
    var addWatchedTagHandler: suspend (String) -> AppResult<List<SubscriptionTag>> = { name ->
        AppResult.Success(emptyList())
    },
    var removeWatchedTagHandler: suspend (SubscriptionTag) -> AppResult<List<SubscriptionTag>> = {
        AppResult.Success(emptyList())
    },
    var watchedHandler: suspend (Int) -> AppResult<SubscriptionsPage> = { page ->
        AppResult.Success(SubscriptionsPage(galleries = emptyList(), pagination = PageInfo(currentPage = page + 1)))
    },
) : SubscriptionsRepository {
    val tags = MutableStateFlow(initialTags)
    val watchedRequests = mutableListOf<Int>()
    val addRequests = mutableListOf<String>()
    val removeRequests = mutableListOf<SubscriptionTag>()
    var refreshTagCalls: Int = 0
        private set

    override fun observeTags(): Flow<List<SubscriptionTag>> = tags

    override suspend fun refreshTags(): AppResult<List<SubscriptionTag>> {
        refreshTagCalls += 1
        val result = refreshTagsHandler()
        if (result is AppResult.Success) tags.value = result.value
        return result
    }

    override suspend fun addWatchedTag(tagName: String): AppResult<List<SubscriptionTag>> {
        addRequests += tagName
        val result = addWatchedTagHandler(tagName)
        if (result is AppResult.Success) tags.value = result.value
        return result
    }

    override suspend fun removeWatchedTag(tag: SubscriptionTag): AppResult<List<SubscriptionTag>> {
        removeRequests += tag
        val result = removeWatchedTagHandler(tag)
        if (result is AppResult.Success) tags.value = result.value
        return result
    }

    override suspend fun refreshWatched(page: Int): AppResult<SubscriptionsPage> {
        watchedRequests += page
        return watchedHandler(page)
    }
}

object FakeTopListData {
    fun board(
        category: TopListCategory,
        period: TopListPeriod,
        entries: List<TopListEntry> = emptyList(),
    ): TopListBoard = TopListBoard(
        topListId = topListBoardId(category, period),
        title = "${category.name} ${period.name}",
        category = category,
        period = period,
        entries = entries,
    )

    fun overview(): TopListOverview = TopListOverview(
        title = "EHG Toplists",
        boards = TopListCategory.entries.flatMap { category ->
            listOf(
                TopListPeriod.ALL_TIME,
                TopListPeriod.PAST_YEAR,
                TopListPeriod.PAST_MONTH,
                TopListPeriod.YESTERDAY,
            ).map { period ->
                board(
                    category = category,
                    period = period,
                    entries = (1..3).map { rank ->
                        TopListEntry(
                            rank = rank,
                            title = "${category.name} 条目 $rank",
                            url = "https://example.invalid/toplist/${category.name}/${period.name}/$rank",
                            gid = if (category == TopListCategory.GALLERIES) rank.toLong() else null,
                            token = if (category == TopListCategory.GALLERIES) "top$rank" else null,
                        )
                    },
                )
            }
        },
    )

    fun ranked(
        topListId: Int,
        page: Int = 0,
        count: Int = 4,
        hasMore: Boolean = false,
        totalPages: Int? = null,
        prefix: String = "榜单",
    ): TopListGalleryPage {
        val startIndex = page * count
        return TopListGalleryPage(
            title = "Toplist $topListId",
            rankings = (1..count).map { offset ->
                val index = startIndex + offset
                TopListRankedGallery(
                    rank = index,
                    score = 2_000_000L - index,
                    gallery = FakeGalleryData.summary(index, prefix = prefix),
                )
            },
            pagination = PageInfo(
                currentPage = page + 1,
                totalPages = totalPages ?: if (hasMore) page + 2 else page + 1,
                nextUrl = if (hasMore) "https://example.invalid/toplist.php?tl=$topListId&p=${page + 2}" else null,
            ),
        )
    }
}

class FakeTopListRepository(
    var onOverview: suspend () -> AppResult<TopListOverview> = { AppResult.Success(FakeTopListData.overview()) },
    var onRanked: suspend (Int, Int) -> AppResult<TopListGalleryPage> = { topListId, page ->
        AppResult.Success(FakeTopListData.ranked(topListId, page))
    },
) : TopListRepository {
    val rankedRequests = mutableListOf<Pair<Int, Int>>()
    var overviewCalls: Int = 0
        private set

    override suspend fun getOverview(): AppResult<TopListOverview> {
        overviewCalls += 1
        return onOverview()
    }

    override suspend fun getRankedGalleries(topListId: Int, page: Int): AppResult<TopListGalleryPage> {
        rankedRequests += topListId to page
        return onRanked(topListId, page)
    }
}
