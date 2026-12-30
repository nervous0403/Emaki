package com.emaki.feature.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.domain.settings.TagDisplayMode
import com.emaki.domain.tag.EmptyTagTranslations
import com.emaki.domain.tag.TagTranslations

enum class GalleryCardMenuAction {
    READ,
    DOWNLOAD,
    FAVORITE,
}

data class GalleryCardMenuTarget(
    val gid: Long,
    val token: String,
    val title: String,
)

internal fun galleryWebLink(gid: Long, token: String): String = "https://e-hentai.org/g/$gid/$token/"

/** Long-press context menu for gallery cards and detail preview tiles. */
@Composable
internal fun GalleryCardContextMenu(
    expanded: Boolean,
    target: GalleryCardMenuTarget,
    onDismissRequest: () -> Unit,
    onAction: (GalleryCardMenuAction) -> Unit,
    tagTranslations: TagTranslations = EmptyTagTranslations,
    tagDisplayMode: TagDisplayMode = TagDisplayMode.ENGLISH,
    previewTags: List<String> = emptyList(),
    onTagClick: ((String) -> Unit)? = null,
) {
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = Modifier.testTag("card_menu"),
    ) {
        if (previewTags.isNotEmpty() && onTagClick != null) {
            PreviewTagLinks(
                rawTags = previewTags,
                tagTranslations = tagTranslations,
                tagDisplayMode = tagDisplayMode,
                onTagClick = { rawTag ->
                    onDismissRequest()
                    onTagClick(rawTag)
                },
            )
            HorizontalDivider()
        }
        DropdownMenuItem(
            text = { Text(stringResource(R.string.card_menu_copy_title)) },
            onClick = {
                clipboard.setText(AnnotatedString(target.title))
                onDismissRequest()
            },
            modifier = Modifier.testTag("card_menu_copy_title"),
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.card_menu_copy_link)) },
            onClick = {
                clipboard.setText(AnnotatedString(galleryWebLink(target.gid, target.token)))
                onDismissRequest()
            },
            modifier = Modifier.testTag("card_menu_copy_link"),
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.card_menu_open_browser)) },
            onClick = {
                runCatching { uriHandler.openUri(galleryWebLink(target.gid, target.token)) }
                onDismissRequest()
            },
            modifier = Modifier.testTag("card_menu_open_browser"),
        )
        HorizontalDivider()
        Column {
            MenuActionItem(
                label = stringResource(R.string.card_menu_read),
                tag = "card_menu_read",
                action = GalleryCardMenuAction.READ,
                onDismissRequest = onDismissRequest,
                onAction = onAction,
            )
            MenuActionItem(
                label = stringResource(R.string.card_menu_download),
                tag = "card_menu_download",
                action = GalleryCardMenuAction.DOWNLOAD,
                onDismissRequest = onDismissRequest,
                onAction = onAction,
            )
            MenuActionItem(
                label = stringResource(R.string.card_menu_favorite),
                tag = "card_menu_favorite",
                action = GalleryCardMenuAction.FAVORITE,
                onDismissRequest = onDismissRequest,
                onAction = onAction,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PreviewTagLinks(
    rawTags: List<String>,
    tagTranslations: TagTranslations,
    tagDisplayMode: TagDisplayMode,
    onTagClick: (String) -> Unit,
) {
    val colors = FolioTheme.colors
    Column(
        modifier = Modifier
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("card_menu_tags"),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            rawTags.take(8).forEach { rawTag ->
                val trimmed = rawTag.trim()
                if (trimmed.isEmpty()) return@forEach
                val separator = trimmed.indexOf(':')
                val namespace = if (separator > 0) trimmed.substring(0, separator) else ""
                val tag = if (separator > 0) trimmed.substring(separator + 1) else trimmed
                val label = tagDisplayLabel(namespace, tag, tagTranslations, tagDisplayMode)
                Text(
                    text = label,
                    style = FolioTypography.Meta.copy(fontSize = 11.5.sp, lineHeight = 15.sp),
                    color = colors.primary,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.primarySoft)
                        .clickable(role = Role.Button) { onTagClick(trimmed) }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("card_menu_tag_$trimmed"),
                )
            }
        }
    }
}

@Composable
private fun MenuActionItem(
    label: String,
    tag: String,
    action: GalleryCardMenuAction,
    onDismissRequest: () -> Unit,
    onAction: (GalleryCardMenuAction) -> Unit,
) {
    DropdownMenuItem(
        text = { Text(label) },
        onClick = {
            onDismissRequest()
            onAction(action)
        },
        modifier = Modifier.testTag(tag),
    )
}
