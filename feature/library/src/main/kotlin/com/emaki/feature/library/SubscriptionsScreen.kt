package com.emaki.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.emaki.core.common.result.AppError
import com.emaki.core.designsystem.components.FolioButton
import com.emaki.core.designsystem.components.FolioButtonVariant
import com.emaki.core.designsystem.components.FolioEmptyState
import com.emaki.core.designsystem.components.FolioErrorState
import com.emaki.core.designsystem.components.FolioGalleryWaterfall
import com.emaki.core.designsystem.components.FolioIconButton
import com.emaki.core.designsystem.components.FolioIconButtonStyle
import com.emaki.core.designsystem.components.FolioSectionHeader
import com.emaki.core.designsystem.components.FolioSkeletonBlock
import com.emaki.core.designsystem.components.FolioToastHost
import com.emaki.core.designsystem.components.FolioToastMessage
import com.emaki.core.designsystem.components.FolioToastPlacement
import com.emaki.core.designsystem.components.FolioTopBar
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioLayout
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.hairlineBorder
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.library.SubscriptionTag

@Composable
fun SubscriptionsRoute(
    viewModel: SubscriptionsViewModel,
    compact: Boolean,
    expanded: Boolean,
    onOpenGallery: (GallerySummary) -> Unit,
    onOpenTag: (String) -> Unit,
    onOpenLogin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        viewModel.start()
    }
    val actions = SubscriptionsActions(
        onRefresh = viewModel::refresh,
        onLoadMore = viewModel::loadMore,
        onOpenAddDialog = viewModel::openAddDialog,
        onDismissAddDialog = viewModel::dismissAddDialog,
        onTagNameChange = viewModel::onTagNameChange,
        onSubmitAddTag = viewModel::submitAddTag,
        onRemoveTag = viewModel::removeTag,
        onOpenTag = { tag -> onOpenTag(tag.name) },
        onOpenGallery = onOpenGallery,
        onOpenLogin = onOpenLogin,
        onDismissNotice = viewModel::dismissNotice,
    )
    SubscriptionsScreen(
        state = state,
        actions = actions,
        compact = compact,
        expanded = expanded,
        modifier = modifier,
    )
}

@Composable
private fun subscriptionsNoticeToastMessage(notice: SubscriptionsNotice): FolioToastMessage {
    val text = when (notice) {
        is SubscriptionsNotice.Subscribed ->
            stringResource(R.string.subscriptions_notice_subscribed, notice.name)
        is SubscriptionsNotice.Unsubscribed ->
            stringResource(R.string.subscriptions_notice_unsubscribed, notice.name)
        is SubscriptionsNotice.ActionFailed ->
            stringResource(
                R.string.subscriptions_notice_failed,
                stringResource(notice.error.messageRes()),
            )
    }
    return FolioToastMessage(
        text = text,
        isError = notice.isError,
        testTag = "subscriptions_notice",
        dismissTag = "subscriptions_notice_dismiss",
        dismissContentDescription = stringResource(R.string.library_notice_dismiss),
    )
}

@Composable
fun SubscriptionsScreen(
    state: SubscriptionsUiState,
    actions: SubscriptionsActions,
    compact: Boolean,
    expanded: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    val pageMargin = if (compact) FolioLayout.Phone.PageMargin else FolioLayout.Tablet.PageMargin
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("subscriptions_screen"),
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .then(if (compact) Modifier else Modifier.widthIn(max = DiscoverContentMaxWidth))
                    .fillMaxWidth()
                    .statusBarsPadding(),
            ) {
                SubscriptionsHeader(
                    state = state,
                    actions = actions,
                    compact = compact,
                    pageMargin = pageMargin,
                )
                when {
                    !state.accountResolved -> SubscriptionsResolving()
                    !state.signedIn -> SubscriptionsSignedOut(actions = actions)
                    else -> SubscriptionsSignedIn(
                        state = state,
                        actions = actions,
                        compact = compact,
                        pageMargin = pageMargin,
                    )
                }
            }
        }
        val toast = state.notice?.let { subscriptionsNoticeToastMessage(it) }
        FolioToastHost(
            message = toast,
            placement = if (compact) FolioToastPlacement.TopCenter else FolioToastPlacement.TopEnd,
            onDismiss = actions.onDismissNotice,
        )
    }
    state.addDialog?.let { dialog ->
        AddTagOverlay(dialog = dialog, actions = actions, expanded = expanded)
    }
}

@Composable
private fun SubscriptionsHeader(
    state: SubscriptionsUiState,
    actions: SubscriptionsActions,
    compact: Boolean,
    pageMargin: Dp,
) {
    val titleStyle = if (compact) FolioTypography.Display else FolioTypography.DisplayTablet
    FolioTopBar(
        title = stringResource(R.string.subscriptions_title),
        kicker = stringResource(R.string.subscriptions_kicker),
        titleStyle = titleStyle,
        startPadding = pageMargin,
        actions = {
            if (state.signedIn) {
                FolioIconButton(
                    icon = FolioIcons.Refresh,
                    contentDescription = stringResource(R.string.subscriptions_refresh_desc),
                    onClick = actions.onRefresh,
                    enabled = !state.isRefreshing && !state.initialLoading && !state.mutating,
                    modifier = Modifier.testTag("subscriptions_refresh"),
                )
            }
        },
    )
}

@Composable
private fun SubscriptionsResolving() {
    val colors = FolioTheme.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = FolioLayout.Phone.PageMargin),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.testTag("subscriptions_resolving"),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.dp,
                color = colors.primary,
            )
            Text(
                text = stringResource(R.string.subscriptions_resolving),
                style = FolioTypography.Meta,
                color = colors.textTertiary,
            )
        }
    }
}

@Composable
private fun SubscriptionsSignedOut(actions: SubscriptionsActions) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = FolioLayout.Phone.PageMargin),
        contentAlignment = Alignment.Center,
    ) {
        FolioEmptyState(
            icon = FolioIcons.Rss,
            title = stringResource(R.string.subscriptions_signed_out_title),
            message = stringResource(R.string.subscriptions_signed_out_message),
            actionLabel = stringResource(R.string.subscriptions_login_action),
            onAction = actions.onOpenLogin,
            modifier = Modifier.testTag("subscriptions_signed_out"),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubscriptionsSignedIn(
    state: SubscriptionsUiState,
    actions: SubscriptionsActions,
    compact: Boolean,
    pageMargin: androidx.compose.ui.unit.Dp,
) {
    val colors = FolioTheme.colors
    Column(modifier = Modifier.fillMaxSize()) {
        if (state.refreshError != null && state.galleries.isNotEmpty()) {
            LibraryErrorBanner(
                message = stringResource(
                    R.string.subscriptions_refresh_failed,
                    stringResource(state.refreshError.messageRes()),
                ),
                retryLabel = stringResource(R.string.subscriptions_retry),
                onRetry = actions.onRefresh,
                modifier = Modifier
                    .padding(horizontal = pageMargin)
                    .padding(bottom = 8.dp)
                    .testTag("subscriptions_refresh_error"),
                retryTag = "subscriptions_refresh_retry",
            )
        }
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = actions.onRefresh,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            FolioGalleryWaterfall(
                compact = compact,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("subscriptions_grid"),
                contentPadding = PaddingValues(
                    start = pageMargin,
                    end = pageMargin,
                    top = 8.dp,
                    bottom = 24.dp,
                ),
                verticalItemSpacing = if (compact) 16.dp else 18.dp,
            ) {
                item(key = "tags_header", span = StaggeredGridItemSpan.FullLine) {
                    TagsHeader(
                        count = state.tags.size,
                        enabled = !state.mutating,
                        onAdd = actions.onOpenAddDialog,
                    )
                }
                if (state.tags.isEmpty()) {
                    item(key = "tags_empty", span = StaggeredGridItemSpan.FullLine) {
                        TagsEmptyCard(
                            enabled = !state.mutating,
                            onAdd = actions.onOpenAddDialog,
                        )
                    }
                } else {
                    state.tagGroups.forEach { group ->
                        item(
                            key = "tags_group_${group.namespace}",
                            span = StaggeredGridItemSpan.FullLine,
                        ) {
                            TagGroup(
                                group = group,
                                enabled = !state.mutating,
                                onOpenTag = actions.onOpenTag,
                                onRemoveTag = actions.onRemoveTag,
                            )
                        }
                    }
                }
                item(key = "watched_header", span = StaggeredGridItemSpan.FullLine) {
                    FolioSectionHeader(
                        title = stringResource(R.string.subscriptions_watched_section),
                        trailing = state.headerCount?.let {
                            stringResource(R.string.subscriptions_watched_count, it)
                        } ?: state.totalPages?.let { stringResource(R.string.toplist_total_pages, it) },
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .testTag("subscriptions_watched_header"),
                    )
                }
                watchedContent(
                    state = state,
                    actions = actions,
                )
            }
        }
    }
}

private fun LazyStaggeredGridScope.watchedContent(
    state: SubscriptionsUiState,
    actions: SubscriptionsActions,
) {
    val fullSpan = StaggeredGridItemSpan.FullLine
    when {
        state.initialLoading && state.galleries.isEmpty() -> {
            item(key = "watched_loading", span = fullSpan) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("subscriptions_loading"),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    repeat(2) {
                        FolioSkeletonBlock(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp),
                        )
                    }
                }
            }
        }
        state.galleries.isEmpty() && state.refreshError != null -> {
            item(key = "watched_error", span = fullSpan) {
                FolioErrorState(
                    title = stringResource(R.string.subscriptions_error_title),
                    message = stringResource(state.refreshError.messageRes()),
                    retryLabel = stringResource(R.string.subscriptions_retry),
                    onRetry = actions.onRefresh,
                    modifier = Modifier.testTag("subscriptions_error"),
                )
            }
        }
        state.galleries.isEmpty() -> {
            item(key = "watched_empty", span = fullSpan) {
                if (!state.hasWatchedTags || state.tags.isEmpty()) {
                    FolioEmptyState(
                        icon = FolioIcons.Rss,
                        title = stringResource(R.string.subscriptions_watched_no_tags_title),
                        message = stringResource(R.string.subscriptions_watched_no_tags_message),
                        modifier = Modifier.testTag("subscriptions_watched_empty"),
                    )
                } else {
                    FolioEmptyState(
                        icon = FolioIcons.Rss,
                        title = stringResource(R.string.subscriptions_watched_empty_title),
                        message = stringResource(R.string.subscriptions_watched_empty_message),
                        actionLabel = stringResource(R.string.subscriptions_retry),
                        onAction = actions.onRefresh,
                        modifier = Modifier.testTag("subscriptions_watched_empty"),
                    )
                }
            }
        }
        else -> {
            items(
                count = state.galleries.size,
                key = { index -> "watched_${state.galleries[index].gid}" },
            ) { index ->
                val summary = state.galleries[index]
                DiscoverGalleryCard(
                    summary = summary,
                    onClick = { actions.onOpenGallery(summary) },
                    modifier = Modifier.testTag("subscriptions_card_${summary.gid}"),
                )
            }
            if (state.appendLoading || state.appendError != null || state.hasMore) {
                item(key = "watched_append_footer", span = fullSpan) {
                    LibraryLoadMoreFooter(
                        loading = state.appendLoading,
                        error = state.appendError,
                        loadMoreLabel = stringResource(R.string.subscriptions_load_more),
                        loadingLabel = stringResource(R.string.subscriptions_load_more_loading),
                        errorLabel = stringResource(R.string.subscriptions_load_more_error),
                        retryLabel = stringResource(R.string.subscriptions_retry),
                        onLoadMore = actions.onLoadMore,
                        tagPrefix = "subscriptions",
                        modifier = Modifier.testTag("subscriptions_append_footer"),
                    )
                }
            }
        }
    }
}

@Composable
private fun TagsHeader(
    count: Int,
    enabled: Boolean,
    onAdd: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("subscriptions_tags_header"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FolioSectionHeader(
            title = stringResource(R.string.subscriptions_tags_section),
            trailing = stringResource(R.string.subscriptions_tags_count, count),
            modifier = Modifier.weight(1f),
        )
        FolioIconButton(
            icon = FolioIcons.Plus,
            contentDescription = stringResource(R.string.subscriptions_add_tag),
            onClick = onAdd,
            style = FolioIconButtonStyle.Surface,
            enabled = enabled,
            modifier = Modifier.testTag("subscriptions_add_tag"),
        )
    }
}

@Composable
private fun TagsEmptyCard(
    enabled: Boolean,
    onAdd: () -> Unit,
) {
    val colors = FolioTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(FolioShapes.Card)
            .background(colors.card)
            .hairlineBorder(colors.border, FolioShapes.Card)
            .padding(16.dp)
            .testTag("subscriptions_tags_empty"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.subscriptions_tags_empty_title),
            style = FolioTypography.Section,
            color = colors.text,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.subscriptions_tags_empty_message),
            style = FolioTypography.Meta,
            color = colors.textTertiary,
            textAlign = TextAlign.Center,
        )
        FolioButton(
            text = stringResource(R.string.subscriptions_add_tag),
            onClick = onAdd,
            variant = FolioButtonVariant.Tonal,
            icon = FolioIcons.Plus,
            enabled = enabled,
            modifier = Modifier.testTag("subscriptions_add_tag_empty"),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagGroup(
    group: SubscriptionTagGroup,
    enabled: Boolean,
    onOpenTag: (SubscriptionTag) -> Unit,
    onRemoveTag: (SubscriptionTag) -> Unit,
) {
    val colors = FolioTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("subscriptions_tag_group_${group.namespace}"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = subscriptionNamespaceLabel(group.namespace),
            style = FolioTypography.Kicker,
            color = colors.textTertiary,
            maxLines = 1,
            modifier = Modifier.testTag("subscriptions_namespace_${group.namespace}"),
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            group.tags.forEach { tag ->
                SubscriptionTagChip(
                    tag = tag,
                    enabled = enabled,
                    onClick = { onOpenTag(tag) },
                    onRemove = { onRemoveTag(tag) },
                )
            }
        }
    }
}

@Composable
private fun SubscriptionTagChip(
    tag: SubscriptionTag,
    enabled: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    val colors = FolioTheme.colors
    val accent = parseTagColor(tag.color)
    Row(
        modifier = Modifier
            .height(36.dp)
            .clip(FolioShapes.Pill)
            .background(colors.card)
            .hairlineBorder(accent ?: colors.border, FolioShapes.Pill)
            .testTag("subscription_tag_${tag.name}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(start = 12.dp, end = 2.dp)
                .testTag("subscription_tag_open_${tag.name}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = tag.name,
                style = FolioTypography.Label,
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (tag.weight != 0) {
                Text(
                    text = tag.weight.toString(),
                    style = FolioTypography.Mono,
                    color = colors.textTertiary,
                    maxLines = 1,
                )
            }
        }
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable(enabled = enabled, role = Role.Button, onClick = onRemove)
                .testTag("subscription_tag_remove_${tag.name}"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = FolioIcons.Close,
                contentDescription = stringResource(R.string.subscriptions_tag_remove_desc, tag.name),
                tint = colors.textTertiary,
                modifier = Modifier.size(13.dp),
            )
        }
    }
}

@Composable
private fun AddTagOverlay(
    dialog: AddTagDialogState,
    actions: SubscriptionsActions,
    expanded: Boolean,
) {
    val colors = FolioTheme.colors
    LibraryOverlay(expanded = expanded, onDismissRequest = actions.onDismissAddDialog) {
        Text(
            text = stringResource(R.string.subscriptions_add_dialog_title),
            style = FolioTypography.Section,
            color = colors.text,
            modifier = Modifier.testTag("subscriptions_add_dialog"),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.subscriptions_add_dialog_desc),
            style = FolioTypography.Meta,
            color = colors.textTertiary,
        )
        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(FolioShapes.Md)
                .background(colors.card)
                .hairlineBorder(
                    if (dialog.error != null || dialog.serverError != null) colors.rose else colors.border,
                    FolioShapes.Md,
                )
                .padding(horizontal = 13.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (dialog.name.isEmpty()) {
                Text(
                    text = stringResource(R.string.subscriptions_add_dialog_placeholder),
                    style = FolioTypography.Body,
                    color = colors.textTertiary,
                )
            }
            BasicTextField(
                value = dialog.name,
                onValueChange = actions.onTagNameChange,
                singleLine = true,
                enabled = !dialog.submitting,
                textStyle = FolioTypography.Body.copy(color = colors.text),
                cursorBrush = SolidColor(colors.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("subscriptions_add_tag_input"),
            )
        }
        val errorText = when {
            dialog.error != null -> stringResource(
                when (dialog.error) {
                    TagNameError.EMPTY -> R.string.subscriptions_add_error_empty
                    TagNameError.TOO_LONG -> R.string.subscriptions_add_error_too_long
                },
            )
            dialog.serverError != null -> stringResource(dialog.serverError.messageRes())
            else -> null
        }
        if (errorText != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = errorText,
                style = FolioTypography.Meta,
                color = colors.rose,
                modifier = Modifier.testTag("subscriptions_add_tag_error"),
            )
        }
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FolioButton(
                text = stringResource(R.string.subscriptions_add_cancel),
                onClick = actions.onDismissAddDialog,
                variant = FolioButtonVariant.Tonal,
                enabled = !dialog.submitting,
                modifier = Modifier.testTag("subscriptions_add_cancel"),
            )
            FolioButton(
                text = if (dialog.submitting) {
                    stringResource(R.string.subscriptions_add_saving)
                } else {
                    stringResource(R.string.subscriptions_add_submit)
                },
                onClick = actions.onSubmitAddTag,
                variant = FolioButtonVariant.Primary,
                enabled = !dialog.submitting,
                modifier = Modifier.testTag("subscriptions_add_submit"),
            )
        }
    }
}

private fun parseTagColor(raw: String?): Color? {
    val value = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return runCatching {
        val normalized = if (value.startsWith("#")) value else "#$value"
        Color(android.graphics.Color.parseColor(normalized))
    }.getOrNull()
}

internal val DiscoverContentMaxWidth = 1200.dp
