package com.emaki.feature.library

import androidx.compose.runtime.Immutable
import com.emaki.core.common.result.AppError
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.toplist.TopListBoard
import com.emaki.domain.toplist.TopListCategory
import com.emaki.domain.toplist.TopListEntry
import com.emaki.domain.toplist.TopListPeriod
import com.emaki.domain.toplist.TopListRankedGallery

@Immutable
data class TopListUiState(
    val overviewLoading: Boolean = false,
    val overviewError: AppError? = null,
    val boards: List<TopListBoard> = emptyList(),
    val selectedCategory: TopListCategory = TopListCategory.GALLERIES,
    val selectedPeriod: TopListPeriod = TopListPeriod.YESTERDAY,
    val loading: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: AppError? = null,
    val title: String? = null,
    val rankings: List<TopListRankedGallery> = emptyList(),
    val overviewEntries: List<TopListEntry> = emptyList(),
    val currentPage: Int = 0,
    val totalPages: Int? = null,
    val hasMore: Boolean = false,
    val loadingMore: Boolean = false,
    val loadMoreError: AppError? = null,
) {
    val availableCategories: List<TopListCategory>
        get() {
            val present = boards.mapNotNull { it.category }.distinct()
            val ordered = TopListCategory.entries.filter { it in present }
            return ordered.ifEmpty { listOf(TopListCategory.GALLERIES) }
        }

    val availablePeriods: List<TopListPeriod>
        get() {
            val present = boards
                .filter { it.category == selectedCategory }
                .mapNotNull { it.period }
                .distinct()
            val ordered = TopListPeriod.entries.filter { it in present }
            return ordered.ifEmpty { listOf(selectedPeriod) }
        }

    val selectedBoard: TopListBoard?
        get() = boards.firstOrNull {
            it.category == selectedCategory && it.period == selectedPeriod
        }

    val isGalleryBoard: Boolean
        get() = selectedCategory == TopListCategory.GALLERIES
}

data class TopListActions(
    val onRefresh: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onSelectCategory: (TopListCategory) -> Unit = {},
    val onSelectPeriod: (TopListPeriod) -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onOpenGallery: (GallerySummary) -> Unit = {},
    val onOpenDetail: (Long, String, String) -> Unit = { _, _, _ -> },
)
