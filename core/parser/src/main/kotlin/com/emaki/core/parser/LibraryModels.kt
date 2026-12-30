package com.emaki.core.parser

enum class FavoriteOrder(val param: String) {
    PUBLISHED("p"),
    FAVORITED("f"),
    ;

    companion object {
        fun fromParam(value: String?): FavoriteOrder? = entries.firstOrNull { it.param == value?.trim() }
    }
}

data class FavoriteFolder(
    val index: Int,
    val name: String,
    val count: Int,
    val isSelected: Boolean = false,
    val url: String? = null,
)

data class FavoritesPage(
    val folders: List<FavoriteFolder>,
    val selectedFolder: Int? = null,
    val order: FavoriteOrder? = null,
    val galleries: List<GallerySummary> = emptyList(),
    val pagination: PageInfo = PageInfo(),
    val resultCount: String? = null,
)

data class SubscriptionsPage(
    val galleries: List<GallerySummary> = emptyList(),
    val pagination: PageInfo = PageInfo(),
    val hasWatchedTags: Boolean = true,
    val resultCount: String? = null,
)
