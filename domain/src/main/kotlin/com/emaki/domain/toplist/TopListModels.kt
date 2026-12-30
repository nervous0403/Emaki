package com.emaki.domain.toplist

import com.emaki.core.common.result.AppResult
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.gallery.PageInfo

enum class TopListCategory(val tens: Int) {
    GALLERIES(1),
    UPLOADERS(2),
    TAGGING(3),
    HENTAI_AT_HOME(4),
    EH_TRACKER(5),
    CLEANUP(6),
    RATING_AND_REVIEWING(7),
}

enum class TopListPeriod(val suffix: Int) {
    ALL_TIME(1),
    PAST_YEAR(2),
    PAST_MONTH(3),
    PAST_WEEK(4),
    YESTERDAY(5),
}

/** Site toplist boards encode category in the tens digit and period in the units digit. */
fun topListBoardId(category: TopListCategory, period: TopListPeriod): Int =
    category.tens * 10 + period.suffix

data class TopListEntry(
    val rank: Int,
    val title: String,
    val url: String,
    val gid: Long? = null,
    val token: String? = null,
)

data class TopListBoard(
    val topListId: Int,
    val title: String,
    val category: TopListCategory? = null,
    val period: TopListPeriod? = null,
    val entries: List<TopListEntry> = emptyList(),
)

data class TopListOverview(
    val title: String? = null,
    val boards: List<TopListBoard> = emptyList(),
)

data class TopListRankedGallery(
    val rank: Int? = null,
    val score: Long? = null,
    val gallery: GallerySummary,
)

data class TopListGalleryPage(
    val title: String? = null,
    val rankings: List<TopListRankedGallery> = emptyList(),
    val pagination: PageInfo = PageInfo(),
)

interface TopListRepository {
    suspend fun getOverview(): AppResult<TopListOverview>

    suspend fun getRankedGalleries(topListId: Int, page: Int = 0): AppResult<TopListGalleryPage>
}
