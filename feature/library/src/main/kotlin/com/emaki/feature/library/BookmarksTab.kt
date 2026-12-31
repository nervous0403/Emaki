package com.emaki.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.emaki.core.designsystem.theme.FolioColors
import com.emaki.core.designsystem.theme.FolioLayout
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.HairlineBorder
import com.emaki.core.designsystem.theme.hairlineBorder
import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.library.Bookmark
import com.emaki.domain.library.BookmarkColor
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal data class BookmarkGalleryGroup(
    val gid: Long,
    val token: String?,
    val title: String,
    val thumbUrl: String?,
    val category: GalleryCategory,
    val uploader: String?,
    val bookmarks: List<Bookmark>,
    val latestUpdatedAt: Long,
)

/** Groups page bookmarks by gallery; recent galleries first and pages ascending inside each group. */
internal fun groupBookmarksByGallery(items: List<Bookmark>): List<BookmarkGalleryGroup> =
    items.groupBy { it.gid }
        .map { (gid, galleryItems) ->
            val bookmarks = galleryItems.sortedWith(
                compareBy<Bookmark> { it.page }.thenBy { it.createdAt },
            )
            val latest = bookmarks.maxWithOrNull(
                compareBy<Bookmark> { it.updatedAt }.thenBy { it.createdAt },
            ) ?: bookmarks.first()
            BookmarkGalleryGroup(
                gid = gid,
                token = latest.token?.takeIf { it.isNotBlank() }
                    ?: bookmarks.firstNotNullOfOrNull { it.token?.takeIf(String::isNotBlank) },
                title = bookmarkTitle(latest),
                thumbUrl = latest.thumbUrl?.takeIf { it.isNotBlank() }
                    ?: bookmarks.firstNotNullOfOrNull { it.thumbUrl?.takeIf(String::isNotBlank) },
                category = latest.category,
                uploader = latest.uploader?.trim()?.takeIf { it.isNotEmpty() }
                    ?: bookmarks.firstNotNullOfOrNull { it.uploader?.trim()?.takeIf(String::isNotEmpty) },
                bookmarks = bookmarks,
                latestUpdatedAt = latest.updatedAt,
            )
        }
        .sortedWith(
            compareByDescending<BookmarkGalleryGroup> { it.latestUpdatedAt }
                .thenByDescending { it.gid },
        )

private fun bookmarkTitle(bookmark: Bookmark): String =
    bookmark.title?.takeIf { it.isNotBlank() }
        ?: bookmark.titleJpn?.takeIf { it.isNotBlank() }
        ?: "#${bookmark.gid}"

internal fun bookmarkTint(color: BookmarkColor, colors: FolioColors): Color = when (color) {
    BookmarkColor.PRIMARY -> colors.primary
    BookmarkColor.AMBER -> colors.star
    BookmarkColor.PINE -> colors.pine
    BookmarkColor.SLATE -> colors.slate
    BookmarkColor.PLUM -> colors.plum
}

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
    val groups = groupBookmarksByGallery(items)
    LazyColumn(
        modifier = modifier.testTag("bookmarks_list"),
        contentPadding = PaddingValues(
            start = pageMargin,
            end = pageMargin,
            top = 6.dp,
            bottom = 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(
            items = groups,
            key = { _, group -> group.gid },
        ) { _, group ->
            BookmarkGalleryCard(
                group = group,
                enabled = !mutating,
                actions = actions,
                modifier = Modifier.testTag("bookmark_group_${group.gid}"),
            )
        }
    }
}

@Composable
private fun BookmarkGalleryCard(
    group: BookmarkGalleryGroup,
    enabled: Boolean,
    actions: BookmarksActions,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    val category = group.category.toFavoriteFolioCategory()
    val author = group.uploader?.let { if (it.startsWith("@")) it else "@$it" }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(FolioShapes.Card)
            .background(colors.card)
            .hairlineBorder(colors.border, FolioShapes.Card),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LibraryThumb(
                thumbUrl = group.thumbUrl,
                modifier = Modifier
                    .size(width = 46.dp, height = 61.dp)
                    .clip(FolioShapes.Md)
                    .hairlineBorder(colors.border, FolioShapes.Md),
                iconSize = 20.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = group.title,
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
                    if (author != null) {
                        Text(
                            text = author,
                            style = FolioTypography.Meta.copy(fontSize = 11.sp, lineHeight = 15.sp),
                            color = colors.textTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.library_bookmarks_group_count, group.bookmarks.size),
                    style = FolioTypography.Mono.copy(fontSize = 9.5.sp),
                    color = colors.textTertiary,
                    maxLines = 1,
                )
            }
        }
        HorizontalDivider(thickness = HairlineBorder.Width, color = colors.border)
        group.bookmarks.forEachIndexed { index, bookmark ->
            BookmarkPageRow(
                bookmark = bookmark,
                galleryTitle = group.title,
                showDivider = index != group.bookmarks.lastIndex,
                enabled = enabled,
                actions = actions,
            )
        }
    }
}

@Composable
private fun BookmarkPageRow(
    bookmark: Bookmark,
    galleryTitle: String,
    showDivider: Boolean,
    enabled: Boolean,
    actions: BookmarksActions,
) {
    val colors = FolioTheme.colors
    val token = bookmark.token?.takeIf { it.isNotBlank() }.orEmpty()
    val title = bookmarkTitle(bookmark).takeIf { it != "#${bookmark.gid}" } ?: galleryTitle
    val tint = bookmarkTint(bookmark.color, colors)
    val note = bookmark.note?.trim()?.takeIf { it.isNotEmpty() }
    val markedAt = formatBookmarkDate(bookmark.updatedAt)?.let {
        stringResource(R.string.library_bookmarks_marked_at, it)
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clickable(role = Role.Button) {
                        actions.onOpenReader(bookmark.gid, token, title, bookmark.page)
                    }
                    .padding(start = 12.dp, end = 4.dp, top = 9.dp, bottom = 9.dp)
                    .testTag("bookmark_row_${bookmark.gid}_${bookmark.page}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(34.dp)
                        .clip(FolioShapes.Pill)
                        .background(tint),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.library_bookmarks_page_format, bookmark.page),
                            style = FolioTypography.Label.copy(fontSize = 12.5.sp, lineHeight = 17.sp),
                            color = colors.text,
                            maxLines = 1,
                        )
                        if (markedAt != null) {
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = markedAt,
                                style = FolioTypography.Mono.copy(fontSize = 9.5.sp),
                                color = colors.textTertiary,
                                maxLines = 1,
                            )
                        }
                    }
                    if (note != null) {
                        Text(
                            text = note,
                            style = FolioTypography.Meta.copy(fontSize = 11.5.sp, lineHeight = 16.sp),
                            color = colors.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            FolioIconButton(
                icon = FolioIcons.Trash,
                contentDescription = stringResource(R.string.library_bookmarks_remove),
                onClick = { actions.onRemove(bookmark.gid, bookmark.page) },
                enabled = enabled,
                modifier = Modifier
                    .padding(end = 8.dp)
                    .testTag("bookmark_remove_${bookmark.gid}_${bookmark.page}"),
            )
        }
        if (showDivider) {
            HorizontalDivider(
                thickness = HairlineBorder.Width,
                color = colors.border,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}

private fun formatBookmarkDate(timestamp: Long): String? {
    if (timestamp <= 0L) return null
    val formatter = DateTimeFormatter.ofPattern("MM-dd", Locale.getDefault())
    return formatter.format(Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()))
}
