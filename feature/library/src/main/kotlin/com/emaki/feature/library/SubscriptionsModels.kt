package com.emaki.feature.library

import androidx.compose.runtime.Immutable
import com.emaki.core.common.result.AppError
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.library.SubscriptionTag

enum class TagNameError {
    EMPTY,
    TOO_LONG,
}

data class AddTagDialogState(
    val name: String = "",
    val error: TagNameError? = null,
    val serverError: AppError? = null,
    val submitting: Boolean = false,
)

sealed interface SubscriptionsNotice {
    data class Subscribed(val name: String) : SubscriptionsNotice
    data class Unsubscribed(val name: String) : SubscriptionsNotice
    data class ActionFailed(val error: AppError) : SubscriptionsNotice

    val isError: Boolean
        get() = this is ActionFailed
}

data class SubscriptionTagGroup(
    val namespace: String,
    val tags: List<SubscriptionTag>,
)

@Immutable
data class SubscriptionsUiState(
    val accountResolved: Boolean = false,
    val signedIn: Boolean = false,
    val tags: List<SubscriptionTag> = emptyList(),
    val galleries: List<GallerySummary> = emptyList(),
    val hasWatchedTags: Boolean = true,
    val initialLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val refreshError: AppError? = null,
    val hasMore: Boolean = false,
    val currentPage: Int = 0,
    val appendLoading: Boolean = false,
    val appendError: AppError? = null,
    val headerCount: String? = null,
    val totalPages: Int? = null,
    val mutating: Boolean = false,
    val addDialog: AddTagDialogState? = null,
    val notice: SubscriptionsNotice? = null,
) {
    /** Watched tags grouped by namespace in mirror (weight) order. */
    val tagGroups: List<SubscriptionTagGroup>
        get() {
            val grouped = LinkedHashMap<String, MutableList<SubscriptionTag>>()
            tags.forEach { tag ->
                grouped.getOrPut(tag.namespace) { mutableListOf() }.add(tag)
            }
            return grouped.map { (namespace, values) -> SubscriptionTagGroup(namespace, values) }
        }
}

data class SubscriptionsActions(
    val onRefresh: () -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onOpenAddDialog: () -> Unit = {},
    val onDismissAddDialog: () -> Unit = {},
    val onTagNameChange: (String) -> Unit = {},
    val onSubmitAddTag: () -> Unit = {},
    val onRemoveTag: (SubscriptionTag) -> Unit = {},
    val onOpenTag: (SubscriptionTag) -> Unit = {},
    val onOpenGallery: (GallerySummary) -> Unit = {},
    val onOpenLogin: () -> Unit = {},
    val onDismissNotice: () -> Unit = {},
)
