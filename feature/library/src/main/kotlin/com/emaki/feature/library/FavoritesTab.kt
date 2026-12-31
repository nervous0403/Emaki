package com.emaki.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emaki.core.common.result.AppError
import com.emaki.core.designsystem.components.FolioButton
import com.emaki.core.designsystem.components.FolioButtonVariant
import com.emaki.core.designsystem.components.FolioDateJumpDialog
import com.emaki.core.designsystem.components.FolioEmptyState
import com.emaki.core.designsystem.components.FolioErrorState
import com.emaki.core.designsystem.components.FolioGalleryCoverCard
import com.emaki.core.designsystem.components.FolioGalleryWaterfall
import com.emaki.core.designsystem.components.FolioIconButton
import com.emaki.core.designsystem.components.FolioPill
import com.emaki.core.designsystem.components.FolioSearchField
import com.emaki.core.designsystem.components.FolioSectionHeader
import com.emaki.core.designsystem.components.FolioSelectionAction
import com.emaki.core.designsystem.components.FolioSelectionDock
import com.emaki.core.designsystem.components.FolioSettingRow
import com.emaki.core.designsystem.components.FolioSkeletonBlock
import com.emaki.core.designsystem.components.FolioToastMessage
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioLayout
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.hairlineBorder
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.library.FavoriteFolder
import com.emaki.domain.library.FavoriteFolderRules
import com.emaki.domain.library.FavoriteOrder
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SelectionDockClearing: Dp = 112.dp

@Composable
internal fun FavoritesTab(
    state: FavoritesUiState,
    actions: FavoritesActions,
    compact: Boolean,
    expanded: Boolean,
    modifier: Modifier = Modifier,
) {
    val pageMargin = if (compact) FolioLayout.Phone.PageMargin else FolioLayout.Tablet.PageMargin
    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("favorites_screen"),
    ) {
        if (!state.signedIn) {
            SignedOutFavorites(state = state, actions = actions)
        } else {
            SignedInFavorites(state = state, actions = actions, compact = compact, pageMargin = pageMargin)
            if (state.selectionMode && compact) {
                val selectionActions = favoritesSelectionActions(state, actions)
                FolioSelectionDock(
                    selectedCount = state.selectedGids.size,
                    actions = selectionActions,
                    onSelectAll = actions.onSelectAll,
                    onClearSelection = actions.onClearSelection,
                    allSelected = state.allSelected,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 14.dp, end = 14.dp, bottom = 20.dp),
                )
            }
        }
    }
    if (state.signedIn) {
        FavoritesOverlays(state = state, actions = actions, expanded = expanded)
    }
}

@Composable
private fun FavoritesOverlays(
    state: FavoritesUiState,
    actions: FavoritesActions,
    expanded: Boolean,
) {
    if (state.moreOpen) {
        FavoritesMoreOverlay(state = state, actions = actions, expanded = expanded)
    }
    if (state.moveDialogOpen) {
        FavoritesMoveOverlay(state = state, actions = actions, expanded = expanded)
    }
    if (state.deleteConfirmOpen) {
        FavoritesDeleteConfirmOverlay(state = state, actions = actions, expanded = expanded)
    }
    state.folderDialog?.let { dialog ->
        FavoritesFolderDialogOverlay(
            dialog = dialog,
            actions = actions,
            expanded = expanded,
        )
    }
    if (state.dateJumpOpen) {
        FolioDateJumpDialog(
            onConfirm = { jump -> actions.onConfirmDateJump(jump.param) },
            onDismissRequest = actions.onDismissDateJump,
            expanded = expanded,
        )
    }
    if (state.folderCreateMenuOpen) {
        FavoritesFolderCreateOverlay(
            actions = actions,
            expanded = expanded,
        )
    }
}

@Composable
private fun SignedOutFavorites(
    state: FavoritesUiState,
    actions: FavoritesActions,
) {
    val colors = FolioTheme.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = FolioLayout.Phone.PageMargin),
        contentAlignment = Alignment.Center,
    ) {
        if (!state.accountResolved) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.testTag("favorites_resolving"),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp,
                    color = colors.primary,
                )
                Text(
                    text = stringResource(R.string.favorites_resolving),
                    style = FolioTypography.Meta,
                    color = colors.textTertiary,
                )
            }
        } else {
            FolioEmptyState(
                icon = FolioIcons.HeartLine,
                title = stringResource(R.string.favorites_signed_out_title),
                message = stringResource(R.string.favorites_signed_out_message),
                actionLabel = stringResource(R.string.favorites_login_action),
                onAction = actions.onOpenLogin,
                modifier = Modifier.testTag("favorites_signed_out"),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SignedInFavorites(
    state: FavoritesUiState,
    actions: FavoritesActions,
    compact: Boolean,
    pageMargin: Dp,
) {
    val colors = FolioTheme.colors
    Column(modifier = Modifier.fillMaxSize()) {
        FolderChipBar(
            state = state,
            actions = actions,
            pageMargin = pageMargin,
        )
        FolioSearchField(
            value = state.keywordInput,
            onValueChange = actions.onKeywordChange,
            placeholder = stringResource(R.string.favorites_search_placeholder),
            onSubmit = actions.onSearchSubmit,
            trailing = if (state.keywordInput.isNotEmpty() || state.activeKeyword.isNotEmpty()) {
                {
                    FolioIconButton(
                        icon = FolioIcons.Close,
                        contentDescription = stringResource(R.string.favorites_search_clear),
                        onClick = actions.onSearchClear,
                        modifier = Modifier.testTag("favorites_search_clear"),
                    )
                }
            } else {
                null
            },
            modifier = Modifier
                .padding(start = pageMargin, end = pageMargin, top = 10.dp)
                .testTag("favorites_search_field"),
            inputModifier = Modifier.testTag("favorites_search_input"),
        )
        val folderName = folderDisplayName(state, state.selectedFolder)
        val updatedText = formatUpdatedAt(state.currentFolder?.updatedAt ?: 0L)
        val folderTrailing = if (state.selectedFolderIsLocal) {
            updatedText?.let { stringResource(R.string.favorites_local_updated_format, it) }
                ?: stringResource(R.string.favorites_local_only)
        } else {
            updatedText?.let { stringResource(R.string.favorites_updated_format, it) }
                ?: stringResource(R.string.favorites_updated_unknown)
        }
        FolioSectionHeader(
            title = folderName,
            trailing = folderTrailing,
            modifier = Modifier
                .padding(start = pageMargin, end = pageMargin, top = 14.dp, bottom = 10.dp)
                .testTag("favorites_section_header"),
        )
        if (state.showingSnapshot) {
            FavoritesSnapshotBanner(
                offline = state.refreshError is AppError.Offline,
                onRetry = actions.onRefresh,
                modifier = Modifier
                    .padding(horizontal = pageMargin)
                    .padding(bottom = 8.dp)
                    .testTag("favorites_snapshot_banner"),
            )
        } else if (state.refreshError != null && state.refreshError !is AppError.AuthRequired) {
            FavoritesRefreshErrorBanner(
                error = state.refreshError,
                onRetry = actions.onRefresh,
                modifier = Modifier
                    .padding(horizontal = pageMargin)
                    .padding(bottom = 8.dp)
                    .testTag("favorites_refresh_error"),
            )
        }
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = actions.onRefresh,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            FavoritesContent(
                state = state,
                actions = actions,
                compact = compact,
                pageMargin = pageMargin,
            )
        }
    }
}

@Composable
private fun FolderChipBar(
    state: FavoritesUiState,
    actions: FavoritesActions,
    pageMargin: Dp,
) {
    val colors = FolioTheme.colors
    val folders = folderListForDisplay(state)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = pageMargin, end = pageMargin - 6.dp, top = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState())
                .testTag("favorites_folders"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            folders.forEach { folder ->
                val name = folder.name.ifBlank {
                    if (folder.isLocal) {
                        stringResource(R.string.favorites_local_folder_default)
                    } else {
                        stringResource(R.string.favorites_folder_default, folder.index)
                    }
                }
                FolioPill(
                    text = name,
                    count = folder.count.toString(),
                    selected = folder.index == state.selectedFolder,
                    onClick = { actions.onSelectFolder(folder.index) },
                    accentColor = if (folder.isLocal) colors.plum else null,
                    accentSoftColor = if (folder.isLocal) colors.plumSoft else null,
                    modifier = Modifier.testTag("favorites_folder_${folder.index}"),
                )
            }
        }
        FolioIconButton(
            icon = FolioIcons.Plus,
            contentDescription = stringResource(R.string.favorites_folder_new_desc),
            onClick = actions.onOpenFolderCreateMenu,
            enabled = !state.mutating,
            modifier = Modifier.testTag("favorites_folder_new"),
        )
    }
}

@Composable
private fun folderListForDisplay(state: FavoritesUiState): List<FavoriteFolder> {
    val fallbackFolders = buildList {
        add(
            FavoriteFolder(
                index = FavoriteFolderRules.localKey(1L),
                name = stringResource(R.string.favorites_local_folder_default),
                count = 0,
                isLocal = true,
            ),
        )
        addAll(
            (0 until FavoriteFolderRules.SLOT_COUNT).map { index ->
                FavoriteFolder(index = index, name = "", count = 0)
            },
        )
    }
    val source = if (state.folders.isNotEmpty()) state.folders else fallbackFolders
    return FavoriteFolderRules.sortForDisplay(source)
}

@Composable
internal fun favoritesSelectionActions(
    state: FavoritesUiState,
    actions: FavoritesActions,
): List<FolioSelectionAction> = listOf(
    FolioSelectionAction(
        icon = FolioIcons.Folder,
        label = stringResource(R.string.favorites_move),
        onClick = actions.onOpenMoveDialog,
        enabled = !state.mutating,
        testTag = "favorites_move_action",
    ),
    FolioSelectionAction(
        icon = FolioIcons.Trash,
        label = stringResource(R.string.favorites_delete),
        onClick = actions.onOpenDeleteConfirm,
        danger = true,
        enabled = !state.mutating,
        testTag = "favorites_delete_action",
    ),
)

@Composable
private fun FavoritesContent(
    state: FavoritesUiState,
    actions: FavoritesActions,
    compact: Boolean,
    pageMargin: Dp,
) {
    val items = state.displayItems
    when {
        state.initialLoading && items.isEmpty() && !state.showingSnapshot -> FavoritesGridSkeleton(
            compact = compact,
            pageMargin = pageMargin,
        )
        items.isEmpty() && state.refreshError != null && !state.showingSnapshot -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            FolioErrorState(
                title = stringResource(R.string.favorites_error_title),
                message = stringResource(state.refreshError.messageRes()),
                retryLabel = stringResource(R.string.favorites_retry),
                onRetry = actions.onRefresh,
                modifier = Modifier.testTag("favorites_error"),
            )
        }
        items.isEmpty() -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            if (state.activeKeyword.isNotBlank()) {
                FolioEmptyState(
                    icon = FolioIcons.Search,
                    title = stringResource(R.string.favorites_search_empty_title),
                    message = stringResource(R.string.favorites_search_empty_message),
                    actionLabel = stringResource(R.string.favorites_search_clear),
                    onAction = actions.onSearchClear,
                    modifier = Modifier.testTag("favorites_search_empty"),
                )
            } else {
                FolioEmptyState(
                    icon = FolioIcons.HeartLine,
                    title = stringResource(R.string.favorites_empty_title),
                    message = stringResource(R.string.favorites_empty_message),
                    actionLabel = stringResource(R.string.favorites_retry),
                    onAction = actions.onRefresh,
                    modifier = Modifier.testTag("favorites_empty"),
                )
            }
        }
        else -> FavoritesGrid(
            state = state,
            items = items,
            actions = actions,
            compact = compact,
            pageMargin = pageMargin,
        )
    }
}

@Composable
private fun FavoritesGrid(
    state: FavoritesUiState,
    items: List<GallerySummary>,
    actions: FavoritesActions,
    compact: Boolean,
    pageMargin: Dp,
) {
    FolioGalleryWaterfall(
        compact = compact,
        modifier = Modifier
            .fillMaxSize()
            .testTag("favorites_grid"),
        contentPadding = PaddingValues(
            start = pageMargin,
            end = pageMargin,
            top = 0.dp,
            bottom = if (state.selectionMode && compact) SelectionDockClearing else 24.dp,
        ),
    ) {
        itemsIndexed(items, key = { _, item -> item.gid }) { _, summary ->
            val selected = state.selectionMode && summary.gid in state.selectedGids
            FavoriteCard(
                summary = summary,
                selected = selected,
                selectionMode = state.selectionMode,
                onClick = {
                    if (state.selectionMode) {
                        actions.onToggleSelect(summary.gid)
                    } else {
                        actions.onOpenGallery(summary)
                    }
                },
                onLongClick = if (state.readOnly || state.mutating) {
                    null
                } else {
                    { actions.onCardLongPress(summary.gid) }
                },
                modifier = Modifier.testTag("favorites_card_${summary.gid}"),
            )
        }
        if (state.appendLoading || state.appendError != null || state.hasMore) {
            item(key = "favorites_append_footer", span = StaggeredGridItemSpan.FullLine) {
                FavoritesAppendFooter(
                    appendLoading = state.appendLoading,
                    appendError = state.appendError,
                    onLoadMore = actions.onLoadMore,
                )
            }
        }
    }
}

@Composable
private fun FavoriteCard(
    summary: GallerySummary,
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    FolioGalleryCoverCard(
        data = summary.toFavoriteCardData(),
        thumbUrl = summary.thumbUrl,
        thumbWidth = summary.thumbWidth,
        thumbHeight = summary.thumbHeight,
        onClick = onClick,
        cardModifier = modifier,
        selected = selected,
        onLongClick = onLongClick,
        coverOverlay = {
            if (selectionMode && selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(colors.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = FolioIcons.Check,
                        contentDescription = null,
                        tint = colors.onPrimary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        },
    )
}

@Composable
private fun FavoritesAppendFooter(
    appendLoading: Boolean,
    appendError: AppError?,
    onLoadMore: () -> Unit,
) {
    val colors = FolioTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            appendLoading -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.testTag("favorites_load_more_loading"),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = colors.primary,
                )
                Text(
                    text = stringResource(R.string.favorites_load_more_loading),
                    style = FolioTypography.Meta,
                    color = colors.textTertiary,
                )
            }
            appendError != null -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.favorites_load_more_error),
                    style = FolioTypography.Meta,
                    color = colors.rose,
                )
                Text(
                    text = stringResource(appendError.messageRes()),
                    style = FolioTypography.Meta,
                    color = colors.textTertiary,
                )
                Spacer(Modifier.height(2.dp))
                FolioButton(
                    text = stringResource(R.string.favorites_retry),
                    onClick = onLoadMore,
                    variant = FolioButtonVariant.Tonal,
                    modifier = Modifier.testTag("favorites_append_retry"),
                )
            }
            else -> FolioButton(
                text = stringResource(R.string.favorites_load_more),
                onClick = onLoadMore,
                variant = FolioButtonVariant.Tonal,
                modifier = Modifier.testTag("favorites_load_more"),
            )
        }
    }
}

@Composable
private fun FavoritesGridSkeleton(
    compact: Boolean,
    pageMargin: Dp,
) {
    FolioGalleryWaterfall(
        compact = compact,
        modifier = Modifier
            .fillMaxSize()
            .testTag("favorites_skeleton"),
        contentPadding = PaddingValues(start = pageMargin, end = pageMargin, bottom = 24.dp),
        userScrollEnabled = false,
    ) {
        items(count = if (compact) 4 else 6) {
            Column(modifier = Modifier.fillMaxWidth()) {
                FolioSkeletonBlock(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(3f / 4f),
                    shape = FolioShapes.Md,
                )
                Spacer(Modifier.height(9.dp))
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    FolioSkeletonBlock(modifier = Modifier.fillMaxWidth().height(14.dp), shape = FolioShapes.Xs)
                    FolioSkeletonBlock(modifier = Modifier.fillMaxWidth(0.62f).height(14.dp), shape = FolioShapes.Xs)
                    FolioSkeletonBlock(modifier = Modifier.size(96.dp, 12.dp), shape = FolioShapes.Xs)
                }
            }
        }
    }
}

@Composable
private fun FavoritesSnapshotBanner(
    offline: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(FolioShapes.Md)
            .background(colors.primarySoft)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = FolioIcons.Info,
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = stringResource(
                if (offline) R.string.favorites_snapshot_offline else R.string.favorites_snapshot_stale,
            ),
            style = FolioTypography.Meta,
            color = colors.text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(R.string.favorites_retry),
            style = FolioTypography.Label,
            color = colors.primary,
            modifier = Modifier
                .clip(FolioShapes.Pill)
                .clickable(role = Role.Button, onClick = onRetry)
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .testTag("favorites_snapshot_retry"),
        )
    }
}

@Composable
private fun FavoritesRefreshErrorBanner(
    error: AppError,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(FolioShapes.Md)
            .background(colors.roseSoft)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = FolioIcons.Info,
            contentDescription = null,
            tint = colors.rose,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = stringResource(R.string.favorites_refresh_failed, stringResource(error.messageRes())),
            style = FolioTypography.Meta,
            color = colors.text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(R.string.favorites_retry),
            style = FolioTypography.Label,
            color = colors.primary,
            modifier = Modifier
                .clip(FolioShapes.Pill)
                .clickable(role = Role.Button, onClick = onRetry)
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .testTag("favorites_refresh_retry"),
        )
    }
}

@Composable
internal fun favoritesNoticeToastMessage(
    state: FavoritesUiState,
    notice: FavoritesNotice,
): FolioToastMessage {
    val content = when (notice) {
        is FavoritesNotice.Moved -> stringResource(
            R.string.favorites_notice_moved,
            notice.count,
            folderDisplayName(state, notice.folderIndex),
        )
        is FavoritesNotice.Removed -> stringResource(R.string.favorites_notice_removed, notice.count)
        is FavoritesNotice.Renamed -> stringResource(
            if (notice.mode == FolderDialogMode.CREATE) {
                R.string.favorites_notice_created
            } else {
                R.string.favorites_notice_renamed
            },
            notice.name,
        )
        is FavoritesNotice.ActionFailed -> stringResource(
            R.string.favorites_notice_failed,
            stringResource(notice.error.messageRes()),
        )
        FavoritesNotice.FolderSlotsFull -> stringResource(R.string.favorites_notice_folder_slots_full)
        FavoritesNotice.OfflineReadOnly -> stringResource(R.string.favorites_notice_offline_read_only)
    }
    return FolioToastMessage(
        text = content,
        isError = notice.isError,
        testTag = "favorites_notice",
        dismissTag = "favorites_notice_dismiss",
        dismissContentDescription = stringResource(R.string.favorites_notice_dismiss),
    )
}

@Composable
private fun FavoritesMoreOverlay(
    state: FavoritesUiState,
    actions: FavoritesActions,
    expanded: Boolean,
) {
    val colors = FolioTheme.colors
    LibraryOverlay(expanded = expanded, onDismissRequest = actions.onDismissMore) {
        val isLocal = state.selectedFolderIsLocal
        Text(
            text = stringResource(R.string.favorites_more_title),
            style = FolioTypography.Section,
            color = colors.text,
        )
        Spacer(Modifier.height(6.dp))
        if (!isLocal) {
            FolioSettingRow(
                title = stringResource(R.string.favorites_action_refresh),
                icon = FolioIcons.Refresh,
                onClick = actions.onRefresh,
                modifier = Modifier.testTag("favorites_action_refresh"),
            )
            FolioSettingRow(
                title = stringResource(R.string.favorites_action_date_jump),
                icon = FolioIcons.Jump,
                onClick = actions.onOpenDateJump,
                modifier = Modifier.testTag("favorites_action_date_jump"),
            )
            FolioSettingRow(
                title = stringResource(R.string.favorites_action_sort_favorited),
                icon = FolioIcons.Sort,
                value = if (state.order == FavoriteOrder.FAVORITED) {
                    stringResource(R.string.favorites_action_current)
                } else {
                    null
                },
                onClick = { actions.onSelectOrder(FavoriteOrder.FAVORITED) },
                modifier = Modifier.testTag("favorites_action_sort_favorited"),
            )
            FolioSettingRow(
                title = stringResource(R.string.favorites_action_sort_published),
                icon = FolioIcons.Sort,
                value = if (state.order == FavoriteOrder.PUBLISHED) {
                    stringResource(R.string.favorites_action_current)
                } else {
                    null
                },
                onClick = { actions.onSelectOrder(FavoriteOrder.PUBLISHED) },
                modifier = Modifier.testTag("favorites_action_sort_published"),
            )
        }
        FolioSettingRow(
            title = stringResource(R.string.favorites_action_rename),
            icon = FolioIcons.Edit,
            onClick = actions.onOpenRenameFolder,
            modifier = Modifier.testTag("favorites_action_rename"),
        )
        FolioSettingRow(
            title = stringResource(R.string.favorites_action_create),
            icon = FolioIcons.Glob,
            onClick = actions.onOpenCreateFolder,
            modifier = Modifier.testTag("favorites_action_create"),
        )
        FolioSettingRow(
            title = stringResource(R.string.favorites_action_create_local),
            icon = FolioIcons.Folder,
            onClick = actions.onOpenCreateLocalFolder,
            showDivider = false,
            modifier = Modifier.testTag("favorites_action_create_local"),
        )
    }
}

@Composable
private fun FavoritesMoveOverlay(
    state: FavoritesUiState,
    actions: FavoritesActions,
    expanded: Boolean,
) {
    val colors = FolioTheme.colors
    val localCurrent = state.selectedFolderIsLocal
    val folders = folderListForDisplay(state).filter { it.isLocal == localCurrent }
    LibraryOverlay(expanded = expanded, onDismissRequest = actions.onDismissMoveDialog) {
        Text(
            text = stringResource(R.string.favorites_move_dialog_title),
            style = FolioTypography.Section,
            color = colors.text,
            modifier = Modifier.testTag("favorites_move_dialog"),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.favorites_move_dialog_message, state.selectedGids.size),
            style = FolioTypography.Meta,
            color = colors.textTertiary,
        )
        Spacer(Modifier.height(6.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            folders.forEachIndexed { position, folder ->
                val current = folder.index == state.selectedFolder
                val name = folder.name.ifBlank {
                    if (folder.isLocal) {
                        stringResource(R.string.favorites_local_folder_default)
                    } else {
                        stringResource(R.string.favorites_folder_default, folder.index)
                    }
                }
                FolioSettingRow(
                    title = name,
                    icon = FolioIcons.Folder,
                    accentIcon = current || folder.isLocal,
                    value = if (current) {
                        stringResource(R.string.favorites_move_current)
                    } else {
                        folder.count.toString()
                    },
                    onClick = if (current) null else ({ actions.onMoveToFolder(folder.index) }),
                    showDivider = position != folders.lastIndex,
                    modifier = Modifier.testTag("favorites_move_folder_${folder.index}"),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            FolioButton(
                text = stringResource(R.string.favorites_move_cancel),
                onClick = actions.onDismissMoveDialog,
                variant = FolioButtonVariant.Tonal,
                modifier = Modifier.testTag("favorites_move_cancel"),
            )
        }
    }
}

@Composable
private fun FavoritesDeleteConfirmOverlay(
    state: FavoritesUiState,
    actions: FavoritesActions,
    expanded: Boolean,
) {
    val colors = FolioTheme.colors
    LibraryOverlay(expanded = expanded, onDismissRequest = actions.onDismissDeleteConfirm) {
        Column(modifier = Modifier.testTag("favorites_delete_dialog")) {
            Text(
                text = stringResource(R.string.favorites_delete_dialog_title),
                style = FolioTypography.Section,
                color = colors.text,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.favorites_delete_dialog_message, state.selectedGids.size),
                style = FolioTypography.Meta,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FolioButton(
                    text = stringResource(R.string.favorites_delete_cancel),
                    onClick = actions.onDismissDeleteConfirm,
                    variant = FolioButtonVariant.Tonal,
                    modifier = Modifier.testTag("favorites_delete_cancel"),
                )
                FolioButton(
                    text = stringResource(R.string.favorites_delete_confirm),
                    onClick = actions.onConfirmDelete,
                    variant = FolioButtonVariant.Primary,
                    modifier = Modifier.testTag("favorites_delete_confirm"),
                )
            }
        }
    }
}

@Composable
private fun FavoritesFolderDialogOverlay(
    dialog: FolderNameDialogState,
    actions: FavoritesActions,
    expanded: Boolean,
) {
    val colors = FolioTheme.colors
    val create = dialog.mode == FolderDialogMode.CREATE
    val titleRes = when {
        dialog.local && create -> R.string.favorites_local_folder_create_title
        dialog.local -> R.string.favorites_local_folder_rename_title
        create -> R.string.favorites_folder_create_title
        else -> R.string.favorites_folder_rename_title
    }
    LibraryOverlay(expanded = expanded, onDismissRequest = actions.onDismissFolderDialog) {
        Text(
            text = stringResource(titleRes),
            style = FolioTypography.Section,
            color = colors.text,
            modifier = Modifier.testTag("favorites_folder_dialog"),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = when {
                dialog.local && create -> stringResource(R.string.favorites_local_folder_create_desc)
                dialog.local -> stringResource(R.string.favorites_local_folder_rename_desc)
                create -> stringResource(R.string.favorites_folder_create_desc, dialog.folderIndex)
                else -> stringResource(R.string.favorites_folder_rename_desc)
            },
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
                    text = stringResource(R.string.favorites_folder_name_placeholder),
                    style = FolioTypography.Body,
                    color = colors.textTertiary,
                )
            }
            BasicTextField(
                value = dialog.name,
                onValueChange = actions.onFolderNameChange,
                singleLine = true,
                enabled = !dialog.submitting,
                textStyle = FolioTypography.Body.copy(color = colors.text),
                cursorBrush = SolidColor(colors.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("favorites_folder_name_input"),
            )
        }
        val errorText = when {
            dialog.error != null -> stringResource(
                when (dialog.error) {
                    FolderNameError.EMPTY -> R.string.favorites_folder_name_error_empty
                    FolderNameError.TOO_LONG -> R.string.favorites_folder_name_error_too_long
                    FolderNameError.DUPLICATE -> R.string.favorites_folder_name_error_duplicate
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
                modifier = Modifier.testTag("favorites_folder_name_error"),
            )
        }
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FolioButton(
                text = stringResource(R.string.favorites_folder_cancel),
                onClick = actions.onDismissFolderDialog,
                variant = FolioButtonVariant.Tonal,
                enabled = !dialog.submitting,
                modifier = Modifier.testTag("favorites_folder_cancel"),
            )
            FolioButton(
                text = if (dialog.submitting) {
                    stringResource(R.string.favorites_folder_saving)
                } else {
                    stringResource(
                        if (create) R.string.favorites_folder_create_confirm else R.string.favorites_folder_save,
                    )
                },
                onClick = actions.onSubmitFolderName,
                variant = FolioButtonVariant.Primary,
                enabled = !dialog.submitting,
                modifier = Modifier.testTag("favorites_folder_submit"),
            )
        }
    }
}

@Composable
private fun FavoritesFolderCreateOverlay(
    actions: FavoritesActions,
    expanded: Boolean,
) {
    val colors = FolioTheme.colors
    LibraryOverlay(expanded = expanded, onDismissRequest = actions.onDismissFolderCreateMenu) {
        Text(
            text = stringResource(R.string.favorites_folder_create_menu_title),
            style = FolioTypography.Section,
            color = colors.text,
            modifier = Modifier.testTag("favorites_folder_create_menu"),
        )
        Spacer(Modifier.height(6.dp))
        FolioSettingRow(
            title = stringResource(R.string.favorites_folder_create_local),
            subtitle = stringResource(R.string.favorites_folder_create_local_desc),
            icon = FolioIcons.Folder,
            onClick = actions.onOpenCreateLocalFolder,
            modifier = Modifier.testTag("favorites_create_local_folder"),
        )
        FolioSettingRow(
            title = stringResource(R.string.favorites_folder_create_online),
            subtitle = stringResource(R.string.favorites_folder_create_online_desc),
            icon = FolioIcons.Glob,
            onClick = actions.onOpenCreateFolder,
            showDivider = false,
            modifier = Modifier.testTag("favorites_create_online_folder"),
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            FolioButton(
                text = stringResource(R.string.favorites_folder_cancel),
                onClick = actions.onDismissFolderCreateMenu,
                variant = FolioButtonVariant.Tonal,
                modifier = Modifier.testTag("favorites_folder_create_cancel"),
            )
        }
    }
}

@Composable
private fun folderDisplayName(state: FavoritesUiState, index: Int): String {
    val folder = state.folders.firstOrNull { it.index == index }
    val name = folder?.name?.takeIf { it.isNotBlank() }
    if (name != null) return name
    return if (folder?.isLocal == true || FavoriteFolderRules.isLocalKey(index)) {
        stringResource(R.string.favorites_local_folder_default)
    } else {
        stringResource(R.string.favorites_folder_default, index)
    }
}

private fun formatUpdatedAt(updatedAt: Long): String? {
    if (updatedAt <= 0L) return null
    val formatter = DateTimeFormatter.ofPattern("MM-dd", Locale.getDefault())
    return formatter.format(Instant.ofEpochMilli(updatedAt).atZone(ZoneId.systemDefault()))
}
