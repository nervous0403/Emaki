package com.emaki.feature.gallery

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.emaki.core.common.result.AppError
import com.emaki.domain.gallery.GallerySummary

enum class GalleryChannel {
    HOME,
    SUBSCRIPTIONS,
    POPULAR,
    TOP_LIST,
    ;

    val supportsPaging: Boolean
        get() = this == HOME || this == POPULAR
}

@Immutable
data class GalleryUiState(
    val channel: GalleryChannel = GalleryChannel.HOME,
    val isRefreshing: Boolean = false,
    val headerCount: String? = null,
    val totalPages: Int? = null,
    val initialLoadCompleted: Boolean = false,
)

data class GalleryScreenState(
    val items: List<GallerySummary> = emptyList(),
    val listStatus: GalleryListStatus = GalleryListStatus.Loading,
    val appendStatus: GalleryAppendStatus = GalleryAppendStatus.Idle,
    val isRefreshing: Boolean = false,
    val refreshError: AppError? = null,
    val totalPages: Int? = null,
)

sealed interface GalleryListStatus {
    data object Loading : GalleryListStatus
    data object Empty : GalleryListStatus
    data object Content : GalleryListStatus
    data class Error(val error: AppError) : GalleryListStatus
}

sealed interface GalleryAppendStatus {
    data object Idle : GalleryAppendStatus
    data object Loading : GalleryAppendStatus
    data class Error(val error: AppError) : GalleryAppendStatus
}

@StringRes
internal fun AppError.messageRes(): Int = when (this) {
    is AppError.Network -> R.string.error_network
    AppError.Timeout -> R.string.error_timeout
    is AppError.Http -> R.string.error_http
    is AppError.RateLimited -> R.string.error_rate_limited
    is AppError.AuthRequired -> R.string.error_auth_required
    is AppError.SiteChallenge -> if (reason == "comment_forbidden") {
        R.string.error_comment_forbidden
    } else {
        R.string.error_site_challenge
    }
    is AppError.Parse -> R.string.error_parse
    is AppError.Decode -> R.string.error_decode
    is AppError.Storage -> R.string.error_storage
    AppError.Offline -> R.string.error_offline
    AppError.Cancelled -> R.string.error_cancelled
}
