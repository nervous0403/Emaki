package com.emaki.feature.gallery

import com.emaki.core.common.result.AppError
import com.emaki.domain.gallery.GalleryPreviewItem

sealed interface PreviewStatus {
    data object Loading : PreviewStatus
    data class Content(val items: List<GalleryPreviewItem>) : PreviewStatus
    data object Empty : PreviewStatus
    data class Error(val error: AppError) : PreviewStatus
}

data class GalleryPreviewUiState(
    val gid: Long = 0L,
    val token: String = "",
    val title: String = "",
    val status: PreviewStatus = PreviewStatus.Loading,
    val currentPage: Int = 0,
    val totalPages: Int? = null,
    val hasNext: Boolean = false,
    val isLoadingMore: Boolean = false,
    val appendError: AppError? = null,
    val isJumping: Boolean = false,
    val pageError: AppError? = null,
    val failedJumpPage: Int? = null,
)
