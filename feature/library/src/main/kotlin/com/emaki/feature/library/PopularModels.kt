package com.emaki.feature.library

import androidx.compose.runtime.Immutable
import com.emaki.core.common.result.AppError
import com.emaki.domain.gallery.GallerySummary

@Immutable
data class PopularUiState(
    val isRefreshing: Boolean = false,
    val headerCount: String? = null,
    val totalPages: Int? = null,
    val initialLoadCompleted: Boolean = false,
)

sealed interface PopularListStatus {
    data object Loading : PopularListStatus
    data object Empty : PopularListStatus
    data object Content : PopularListStatus
    data class Error(val error: AppError) : PopularListStatus
}

sealed interface PopularAppendStatus {
    data object Idle : PopularAppendStatus
    data object Loading : PopularAppendStatus
    data class Error(val error: AppError) : PopularAppendStatus
}

data class PopularScreenState(
    val items: List<GallerySummary> = emptyList(),
    val listStatus: PopularListStatus = PopularListStatus.Loading,
    val appendStatus: PopularAppendStatus = PopularAppendStatus.Idle,
    val isRefreshing: Boolean = false,
    val refreshError: AppError? = null,
    val headerCount: String? = null,
    val totalPages: Int? = null,
)

data class PopularActions(
    val onRefresh: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onRetryAppend: () -> Unit = {},
    val onOpenGallery: (GallerySummary) -> Unit = {},
)
