package com.emaki.core.parser

enum class TopListCategory(val tens: Int) {
    GALLERIES(1),
    UPLOADERS(2),
    TAGGING(3),
    HENTAI_AT_HOME(4),
    EH_TRACKER(5),
    CLEANUP(6),
    RATING_AND_REVIEWING(7),
    ;

    companion object {
        fun fromTopListId(topListId: Int): TopListCategory? =
            entries.firstOrNull { topListId > 0 && topListId / 10 == it.tens }
    }
}

enum class TopListPeriod(val suffix: Int) {
    ALL_TIME(1),
    PAST_YEAR(2),
    PAST_MONTH(3),
    PAST_WEEK(4),
    YESTERDAY(5),
    ;

    companion object {
        fun fromTopListId(topListId: Int): TopListPeriod? =
            entries.firstOrNull { topListId > 0 && topListId % 10 == it.suffix }
    }
}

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

data class TopListPage(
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
