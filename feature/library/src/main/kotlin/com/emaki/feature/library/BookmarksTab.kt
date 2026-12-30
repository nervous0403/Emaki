package com.emaki.feature.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emaki.core.designsystem.components.FolioCategoryStamp
import com.emaki.core.designsystem.components.FolioEmptyState
import com.emaki.core.designsystem.components.FolioIconButton
import com.emaki.core.designsystem.components.FolioToastMessage
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioLayout
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.HairlineBorder
import com.emaki.core.designsystem.theme.hairlineBorder
import com.emaki.domain.library.Bookmark
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun BookmarksTab(
    state: BookmarksUiState,
    actions: BookmarksActions,
    compact: Boolean,
    expanded: Boolean,
    modifier: Modifier = Modifier,
) {
    val pageMargin = if (compact) FolioLayout.Phone.PageMargin else FolioLayout.Tablet.PageMargin
    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("bookmarks_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = FolioLayout.Tablet.ContentMaxWidth)
                .fillMaxWidth(),
        ) {
            BookmarksBody(
                items = state.items,
                mutating = state.mutating,
                actions = actions,
                pageMargin = pageMargin,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )
        }
    }
    if (state.clearConfirmOpen) {
        LibraryConfirmOverlay(
            expanded = expanded,
            title = stringResource(R.string.library_bookmarks_clear_dialog_title),
            message = stringResource(R.string.library_bookmarks_clear_dialog_message),
            cancelLabel = stringResource(R.string.library_bookmarks_clear_cancel),
            confirmLabel = stringResource(R.string.library_bookmarks_clear_confirm),
            onDismiss = actions.onDismissClearConfirm,
            onConfirm = actions.onConfirmClear,
            dialogTag = "bookmarks_clear_dialog",
            cancelTag = "bookmarks_clear_cancel",
            confirmTag = "bookmarks_clear_confirm",
        )
    }
}

@Composable
internal fun bookmarksNoticeToastMessage(notice: BookmarksNotice): FolioToastMessage {
    val text = when (notice) {
        BookmarksNotice.Removed -> stringResource(R.string.library_bookmarks_notice_removed)
        BookmarksNotice.Cleared -> stringResource(R.string.library_bookmarks_notice_cleared)
        is BookmarksNotice.ActionFailed -> stringResource(
            R.string.library_bookmarks_notice_failed,
            stringResource(notice.error.messageRes()),
        )
    }
    return FolioToastMessage(
        text = text,
        isError = notice.isError,
        testTag = "bookmarks_notice",
        dismissTag = "bookmarks_notice_dismiss",
        dismissContentDescription = stringResource(R.string.library_notice_dismiss),
    )
}

@Composable
private fun BookmarksBody(
    items: List<Bookmark>,
    mutating: Boolean,
    actions: BookmarksActions,
    pageMargin: Dp,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) {
        Box(
            modifier = modifier,
            contentAlignment = Alignment.Center,
        ) {
            FolioEmptyState(
                icon = FolioIcons.Bookmark,
                title = stringResource(R.string.library_bookmarks_empty_title),
                message = stringResource(R.string.library_bookmarks_empty_message),
                modifier = Modifier.testTag("bookmarks_empty"),
            )
        }
        return
    }
    LazyColumn(
        modifier = modifier.testTag("bookmarks_list"),
        contentPadding = PaddingValues(
            start = pageMargin,
            end = pageMargin,
            top = 6.dp,
            bottom = 28.dp,
        ),
    ) {
        itemsIndexed(
            items = items,
            key = { _, bookmark -> bookmark.gid },
        ) { index, bookmark ->
            BookmarkRow(
                bookmark = bookmark,
                showDivider = index != items.lastIndex,
                enabled = !mutating,
                actions = actions,
                modifier = Modifier.testTag("bookmark_row_${bookmark.gid}"),
            )
        }
    }
}

@Composable
private fun BookmarkRow(
    bookmark: Bookmark,
    showDivider: Boolean,
    enabled: Boolean,
    actions: BookmarksActions,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    val token = bookmark.token.orEmpty()
    val title = bookmark.title?.takeIf { it.isNotBlank() }
        ?: bookmark.titleJpn?.takeIf { it.isNotBlank() }
        ?: "#${bookmark.gid}"
    val author = bookmark.uploader?.trim()?.takeIf { it.isNotEmpty() }?.let {
        if (it.startsWith("@")) it else "@$it"
    }
    val meta = author.orEmpty()
    val category = bookmark.category.toFavoriteFolioCategory()
    val markedAt = formatBookmarkDate(bookmark.updatedAt)?.let {
        stringResource(R.string.library_bookmarks_marked_at, it)
    }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) {
                    actions.onOpenReader(
                        bookmark.gid,
                        token,
                        title,
                        bookmark.page.takeIf { it > 0 },
                    )
                }
                .padding(vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LibraryThumb(
                thumbUrl = bookmark.thumbUrl,
                modifier = Modifier
                    .size(width = 46.dp, height = 61.dp)
                    .clip(FolioShapes.Md)
                    .hairlineBorder(colors.border, FolioShapes.Md),
                iconSize = 20.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = title,
                    style = FolioTypography.CardTitle.copy(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (category != null) {
                        FolioCategoryStamp(category = category)
                    }
                    if (meta.isNotEmpty()) {
                        Text(
                            text = meta,
                            style = FolioTypography.Meta.copy(fontSize = 11.sp, lineHeight = 15.sp),
                            color = colors.textTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                bookmark.note?.trim()?.takeIf { it.isNotEmpty() }?.let { note ->
                    Text(
                        text = note,
                        style = FolioTypography.Meta.copy(fontSize = 11.sp, lineHeight = 15.sp),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (markedAt != null) {
                    Text(
                        text = markedAt,
                        style = FolioTypography.Mono.copy(fontSize = 9.5.sp),
                        color = colors.textTertiary,
                        maxLines = 1,
                    )
                }
                FolioIconButton(
                    icon = FolioIcons.Trash,
                    contentDescription = stringResource(R.string.library_bookmarks_remove),
                    onClick = { actions.onRemove(bookmark.gid) },
                    enabled = enabled,
                    modifier = Modifier.testTag("bookmark_remove_${bookmark.gid}"),
                )
            }
        }
        if (showDivider) {
            HorizontalDivider(thickness = HairlineBorder.Width, color = colors.border)
        }
    }
}

private fun formatBookmarkDate(timestamp: Long): String? {
    if (timestamp <= 0L) return null
    val formatter = DateTimeFormatter.ofPattern("MM-dd", Locale.getDefault())
    return formatter.format(Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()))
}
