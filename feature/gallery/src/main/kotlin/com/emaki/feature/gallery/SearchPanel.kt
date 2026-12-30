package com.emaki.feature.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emaki.core.designsystem.components.FolioButton
import com.emaki.core.designsystem.components.FolioButtonVariant
import com.emaki.core.designsystem.components.FolioDialog
import com.emaki.core.designsystem.components.FolioIconButton
import com.emaki.core.designsystem.components.FolioIconButtonStyle
import com.emaki.core.designsystem.components.FolioPill
import com.emaki.core.designsystem.components.FolioSegmented
import com.emaki.core.designsystem.components.FolioSheet
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.hairlineBorder
import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.search.SearchFlag

internal const val OFFICIAL_SITE_URL = "https://e-hentai.org/"
private const val CATEGORY_COLUMNS = 2

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SearchPanel(
    initial: SearchFilters,
    expanded: Boolean,
    onApply: (SearchFilters) -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    val uriHandler = LocalUriHandler.current
    var draft by remember(initial) { mutableStateOf(initial) }
    var includeInput by rememberSaveable { mutableStateOf("") }
    var excludeInput by rememberSaveable { mutableStateOf("") }
    var pageFromText by rememberSaveable { mutableStateOf(initial.pageFrom?.toString().orEmpty()) }
    var pageToText by rememberSaveable { mutableStateOf(initial.pageTo?.toString().orEmpty()) }
    var errorText by rememberSaveable { mutableStateOf<String?>(null) }
    var showHelp by rememberSaveable { mutableStateOf(false) }
    val pageInvalidMessage = stringResource(R.string.search_panel_page_invalid)
    val selectableCategories = GalleryCategory.entries.filter { it != GalleryCategory.UNKNOWN }

    fun apply() {
        val from = pageFromText.trim().toIntOrNull()
        val to = pageToText.trim().toIntOrNull()
        val fromInvalid = pageFromText.isNotBlank() && (from == null || from < 0)
        val toInvalid = pageToText.isNotBlank() && (to == null || to < 0)
        if (fromInvalid || toInvalid || (from != null && to != null && from > to)) {
            errorText = pageInvalidMessage
            return
        }
        errorText = null
        onApply(draft.copy(pageFrom = from, pageTo = to))
    }

    val content: @Composable ColumnScope.() -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .testTag("search_panel"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .testTag("search_panel_scroll"),
            ) {
                Text(
                    text = stringResource(R.string.search_panel_title),
                    style = FolioTypography.Section,
                    color = colors.text,
                )

                PanelSectionTitle(stringResource(R.string.search_panel_categories))
                Text(
                    text = stringResource(R.string.search_panel_category_hint),
                    style = FolioTypography.Meta,
                    color = colors.textTertiary,
                )
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_category_grid"),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    selectableCategories
                        .chunked(CATEGORY_COLUMNS)
                        .forEachIndexed { rowIndex, rowCategories ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("search_category_row_$rowIndex"),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                rowCategories.forEach { category ->
                                    val hidden = category in draft.hiddenCategories
                                    CategoryFilterCell(
                                        category = category,
                                        hidden = hidden,
                                        onToggle = {
                                            draft = draft.copy(
                                                hiddenCategories = if (hidden) {
                                                    draft.hiddenCategories - category
                                                } else {
                                                    draft.hiddenCategories + category
                                                },
                                            )
                                        },
                                        onSelectOnly = {
                                            draft = draft.copy(
                                                hiddenCategories = selectableCategories.toSet() - category,
                                            )
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("search_category_${category.name}"),
                                    )
                                }
                            }
                        }
                }

                PanelSectionTitle(stringResource(R.string.search_panel_include_tags))
                PanelTextField(
                    value = includeInput,
                    onValueChange = { includeInput = it },
                    placeholder = stringResource(R.string.search_panel_include_hint),
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "search_include_input",
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.search_panel_tags_hint),
                        style = FolioTypography.Meta,
                        color = colors.textTertiary,
                        modifier = Modifier.weight(1f),
                    )
                    FolioIconButton(
                        icon = FolioIcons.Plus,
                        contentDescription = stringResource(R.string.search_panel_add_tag),
                        onClick = {
                            val tag = includeInput.trim()
                            if (tag.isNotEmpty()) {
                                if (tag !in draft.includeTags) {
                                    draft = draft.copy(includeTags = draft.includeTags + tag)
                                }
                                includeInput = ""
                            }
                        },
                        style = FolioIconButtonStyle.Surface,
                        modifier = Modifier.testTag("search_include_add"),
                    )
                }
                if (draft.includeTags.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        draft.includeTags.forEach { tag ->
                            FolioPill(
                                text = tag,
                                selected = false,
                                onClick = { draft = draft.copy(includeTags = draft.includeTags - tag) },
                                modifier = Modifier.testTag("search_include_tag_$tag"),
                            )
                        }
                    }
                }

                PanelSectionTitle(stringResource(R.string.search_panel_exclude_tags))
                PanelTextField(
                    value = excludeInput,
                    onValueChange = { excludeInput = it },
                    placeholder = stringResource(R.string.search_panel_exclude_hint),
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "search_exclude_input",
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.search_panel_tags_hint),
                        style = FolioTypography.Meta,
                        color = colors.textTertiary,
                        modifier = Modifier.weight(1f),
                    )
                    FolioIconButton(
                        icon = FolioIcons.Plus,
                        contentDescription = stringResource(R.string.search_panel_add_tag),
                        onClick = {
                            val tag = excludeInput.trim().removePrefix("-")
                            if (tag.isNotEmpty()) {
                                if (tag !in draft.excludeTags) {
                                    draft = draft.copy(excludeTags = draft.excludeTags + tag)
                                }
                                excludeInput = ""
                            }
                        },
                        style = FolioIconButtonStyle.Surface,
                        modifier = Modifier.testTag("search_exclude_add"),
                    )
                }
                if (draft.excludeTags.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        draft.excludeTags.forEach { tag ->
                            FolioPill(
                                text = tag,
                                selected = false,
                                onClick = { draft = draft.copy(excludeTags = draft.excludeTags - tag) },
                                modifier = Modifier.testTag("search_exclude_tag_$tag"),
                            )
                        }
                    }
                }

                PanelSectionTitle(stringResource(R.string.search_panel_sort))
                FolioSegmented(
                    options = SearchSortOption.entries.map { stringResource(it.labelRes) },
                    selectedIndex = draft.sort.ordinal,
                    onSelect = { index ->
                        draft = draft.copy(sort = SearchSortOption.entries[index])
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_sort_segmented"),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.search_panel_sort_hint),
                    style = FolioTypography.Meta,
                    color = colors.textTertiary,
                    modifier = Modifier.testTag("search_sort_hint"),
                )

                PanelSectionTitle(stringResource(R.string.search_panel_min_rating))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FolioPill(
                        text = stringResource(R.string.search_panel_rating_any),
                        selected = draft.minRating == null,
                        onClick = { draft = draft.copy(minRating = null) },
                        modifier = Modifier.testTag("search_rating_any"),
                    )
                    (1..5).forEach { rating ->
                        FolioPill(
                            text = stringResource(R.string.search_panel_rating_format, rating),
                            selected = draft.minRating == rating,
                            onClick = { draft = draft.copy(minRating = rating) },
                            modifier = Modifier.testTag("search_rating_$rating"),
                        )
                    }
                }

                PanelSectionTitle(stringResource(R.string.search_panel_page_range))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PanelTextField(
                        value = pageFromText,
                        onValueChange = {
                            pageFromText = it
                            errorText = null
                        },
                        placeholder = stringResource(R.string.search_panel_page_from),
                        modifier = Modifier.weight(1f),
                        numeric = true,
                        testTag = "search_page_from",
                    )
                    PanelTextField(
                        value = pageToText,
                        onValueChange = {
                            pageToText = it
                            errorText = null
                        },
                        placeholder = stringResource(R.string.search_panel_page_to),
                        modifier = Modifier.weight(1f),
                        numeric = true,
                        testTag = "search_page_to",
                    )
                }

                PanelSectionTitle(stringResource(R.string.search_panel_advanced))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SearchFlag.entries.forEach { flag ->
                        val selected = flag in draft.advanceFlags
                        FolioPill(
                            text = stringResource(flag.labelRes()),
                            selected = selected,
                            onClick = {
                                draft = draft.copy(
                                    advanceFlags = if (selected) {
                                        draft.advanceFlags - flag
                                    } else {
                                        draft.advanceFlags + flag
                                    },
                                )
                            },
                            modifier = Modifier.testTag("search_flag_${flag.name}"),
                        )
                    }
                }

                PanelSectionTitle(stringResource(R.string.search_panel_image_search))
                Text(
                    text = stringResource(R.string.search_panel_image_search_desc),
                    style = FolioTypography.Meta,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(8.dp))
                FolioButton(
                    text = stringResource(R.string.search_panel_open_site),
                    onClick = { uriHandler.openUri(OFFICIAL_SITE_URL) },
                    variant = FolioButtonVariant.Tonal,
                    icon = FolioIcons.External,
                    modifier = Modifier.testTag("search_open_site"),
                )

                PanelSectionTitle(stringResource(R.string.search_panel_help))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(FolioShapes.Sm)
                        .clickable(role = Role.Button) { showHelp = !showHelp }
                        .padding(vertical = 8.dp)
                        .testTag("search_help_toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(R.string.search_panel_help_toggle),
                        style = FolioTypography.Label,
                        color = colors.textSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = if (showHelp) FolioIcons.ChevD else FolioIcons.ChevR,
                        contentDescription = null,
                        tint = colors.textTertiary,
                        modifier = Modifier.size(15.dp),
                    )
                }
                if (showHelp) {
                    Text(
                        text = stringResource(R.string.search_panel_help_text),
                        style = FolioTypography.Meta,
                        color = colors.textSecondary,
                        modifier = Modifier.testTag("search_help_text"),
                    )
                }
            }

            if (errorText != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = errorText.orEmpty(),
                    style = FolioTypography.Meta,
                    color = colors.rose,
                    modifier = Modifier.testTag("search_panel_error"),
                )
            }

            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                FolioButton(
                    text = stringResource(R.string.search_panel_reset),
                    onClick = {
                        draft = SearchFilters()
                        includeInput = ""
                        excludeInput = ""
                        pageFromText = ""
                        pageToText = ""
                        errorText = null
                    },
                    variant = FolioButtonVariant.Tonal,
                    modifier = Modifier.testTag("search_panel_reset"),
                )
                FolioButton(
                    text = stringResource(R.string.search_panel_apply),
                    onClick = { apply() },
                    modifier = Modifier.testTag("search_panel_apply"),
                )
            }
        }
    }

    if (expanded) {
        FolioDialog(onDismissRequest = onDismissRequest, modifier = modifier, content = content)
    } else {
        FolioSheet(
            onDismissRequest = onDismissRequest,
            modifier = modifier,
            skipPartiallyExpanded = true,
            content = content,
        )
    }
}

@Composable
private fun CategoryFilterCell(
    category: GalleryCategory,
    hidden: Boolean,
    onToggle: () -> Unit,
    onSelectOnly: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    val accent = category.toFolioCategory()?.color ?: colors.textTertiary
    val localizedLabel = stringResource(category.detailLabelRes())
    val originalLabel = stringResource(category.originalLabelRes())
    val contentColor = if (hidden) colors.textTertiary else Color.White
    Row(
        modifier = modifier
            .height(58.dp)
            .clip(FolioShapes.Md)
            .background(if (hidden) colors.card2 else accent)
            .hairlineBorder(if (hidden) colors.border else Color.Transparent, FolioShapes.Md)
            .semantics { toggleableState = ToggleableState(!hidden) }
            .combinedClickable(
                role = Role.Checkbox,
                onClick = onToggle,
                onDoubleClick = onSelectOnly,
            )
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = localizedLabel,
                style = FolioTypography.Label.copy(
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.W700,
                ),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!originalLabel.equals(localizedLabel, ignoreCase = true)) {
                Text(
                    text = originalLabel,
                    style = FolioTypography.Mono.copy(
                        fontSize = 9.5.sp,
                        lineHeight = 12.sp,
                        letterSpacing = 0.2.sp,
                    ),
                    color = if (hidden) colors.textTertiary else Color.White.copy(alpha = 0.82f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            imageVector = if (hidden) FolioIcons.Close else FolioIcons.Check,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun PanelSectionTitle(text: String) {
    Text(
        text = text,
        style = FolioTypography.Label.copy(fontWeight = FontWeight.W700),
        color = FolioTheme.colors.text,
        modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
    )
}

@Composable
private fun PanelTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    testTag: String,
    modifier: Modifier = Modifier,
    numeric: Boolean = false,
) {
    val colors = FolioTheme.colors
    Box(
        modifier = modifier
            .height(42.dp)
            .clip(FolioShapes.Md)
            .background(colors.card)
            .hairlineBorder(colors.border, FolioShapes.Md)
            .padding(horizontal = 13.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                style = FolioTypography.Meta,
                color = colors.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = { raw ->
                if (numeric) onValueChange(raw.filter { it.isDigit() }.take(5)) else onValueChange(raw)
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text,
            ),
            textStyle = FolioTypography.Body.copy(fontSize = 13.sp, color = colors.text),
            cursorBrush = SolidColor(colors.primary),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag),
        )
    }
}
