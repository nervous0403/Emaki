package com.emaki.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioCategory
import com.emaki.core.designsystem.theme.FolioMetaTone
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.designsystem.theme.FolioTypography

/**
 * Component gallery used by @Preview and screenshot tests to lock Folio theming across Paper / Ink / Black.
 */
@Composable
fun FolioComponentGallery(
    themeMode: FolioThemeMode,
    modifier: Modifier = Modifier,
) {
    EmakiTheme(themeMode = themeMode) {
        val colors = FolioTheme.colors
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(colors.background),
        ) {
            FolioTopBar(
                title = "画廊",
                kicker = "EHVIEWER · FOLIO NO.12",
                actions = {
                    FolioIconButton(
                        icon = FolioIcons.Search,
                        contentDescription = "搜索",
                        onClick = {},
                    )
                    FolioIconButton(
                        icon = FolioIcons.MoreH,
                        contentDescription = "更多",
                        onClick = {},
                    )
                },
            )
            FolioTabs(
                tabs = listOf(
                    FolioTabItem("首页", "128"),
                    FolioTabItem("订阅"),
                    FolioTabItem("热门"),
                    FolioTabItem("排行榜"),
                ),
                selectedIndex = 0,
                onSelect = {},
            )
            Spacer(Modifier.height(12.dp))
            FolioSearchField(
                value = "",
                onValueChange = {},
                placeholder = "搜索标题、标签、作者…",
                modifier = Modifier.padding(horizontal = 20.dp),
                trailing = {
                    FolioIconButton(
                        icon = FolioIcons.Filter,
                        contentDescription = "筛选",
                        onClick = {},
                        style = FolioIconButtonStyle.Surface,
                    )
                },
            )
            Spacer(Modifier.height(16.dp))
            TableSection(title = "BUTTONS · 按钮") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FolioButton(
                        text = "阅读",
                        onClick = {},
                        icon = FolioIcons.Book,
                    )
                    FolioButton(
                        text = "下载",
                        onClick = {},
                        variant = FolioButtonVariant.Tonal,
                        icon = FolioIcons.Download,
                    )
                    FolioButton(
                        text = "收藏",
                        onClick = {},
                        variant = FolioButtonVariant.Ink,
                        icon = FolioIcons.HeartLine,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FolioIconButton(
                        icon = FolioIcons.Back,
                        contentDescription = "返回",
                        onClick = {},
                        style = FolioIconButtonStyle.Surface,
                    )
                    FolioIconButton(
                        icon = FolioIcons.Share,
                        contentDescription = "分享",
                        onClick = {},
                        style = FolioIconButtonStyle.Ink,
                    )
                    FolioIconButton(
                        icon = FolioIcons.Plus,
                        contentDescription = "新建",
                        onClick = {},
                        style = FolioIconButtonStyle.Accent,
                    )
                    FolioPill(text = "默认", selected = true, count = "12", onClick = {})
                    FolioPill(text = "已下载", selected = false, onClick = {})
                }
            }
            TableSection(title = "TAGS · 分类章与语义点") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FolioCategoryStamp(FolioCategory.DOUJINSHI)
                    FolioCategoryStamp(FolioCategory.MANGA)
                    FolioCategoryStamp(FolioCategory.ARTIST_CG)
                    FolioCategoryStamp(FolioCategory.GAME_CG)
                    FolioCategoryStamp(FolioCategory.COSPLAY)
                    FolioCategoryStamp(FolioCategory.LOCAL_IMPORT)
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FolioMetaDot("已下载", FolioMetaTone.Pine)
                    FolioMetaDot("已收藏", FolioMetaTone.Plum)
                    FolioMetaDot("中文", FolioMetaTone.Slate)
                    FolioMetaDot("失败", FolioMetaTone.Rose)
                }
            }
            TableSection(title = "RATING & PROGRESS · 评分与进度") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FolioRatingStars(rating = 4.6, contentDescription = "评分 4.6")
                    Text(
                        text = "4.60 (128)",
                        style = FolioTypography.Mono,
                        color = colors.textSecondary,
                    )
                }
                Spacer(Modifier.height(12.dp))
                FolioProgressBar(
                    progress = 0.72f,
                    contentDescription = "下载进度 72%",
                )
                Spacer(Modifier.height(8.dp))
                FolioProgressBar(progress = 0.35f)
            }
            TableSection(title = "SETTINGS · 设置行与分段") {
                FolioSettingRow(
                    title = "外观",
                    subtitle = "跟随系统 · 纸 / 墨 / 纯墨",
                    value = "跟随系统",
                    icon = FolioIcons.Sun,
                    accentIcon = true,
                    onClick = {},
                )
                FolioSettingRow(
                    title = "阅读",
                    subtitle = "翻页、缩放与亮度",
                    value = "左右",
                    icon = FolioIcons.Book,
                    onClick = {},
                )
                FolioSettingRow(
                    title = "主题",
                    icon = FolioIcons.Moon,
                    showDivider = false,
                    trailing = {
                        FolioSegmented(
                            options = listOf("系统", "纸", "墨", "纯墨"),
                            selectedIndex = 0,
                            onSelect = {},
                            modifier = Modifier.padding(start = 12.dp),
                        )
                    },
                )
            }
            TableSection(title = "STATES · 空态与错误态") {
                FolioEmptyState(
                    icon = FolioIcons.Bookmark,
                    title = "还没有收藏",
                    message = "在详情页点击收藏，这里会出现你的画廊。",
                    actionLabel = "去逛逛",
                    onAction = {},
                )
                FolioErrorState(
                    title = "加载失败",
                    message = "网络连接超时，请检查网络后重试。",
                    retryLabel = "重试",
                    onRetry = {},
                )
            }
            TableSection(title = "OVERLAYS · 弹层") {
                FolioSheetPanel {
                    Text("阅读设置", style = FolioTypography.Section, color = colors.text)
                    Spacer(Modifier.height(6.dp))
                    FolioSettingRow(
                        title = "翻页方式",
                        icon = FolioIcons.Book,
                        showDivider = false,
                        trailing = {
                            FolioSegmented(
                                options = listOf("左右", "上下", "双页"),
                                selectedIndex = 0,
                                onSelect = {},
                                modifier = Modifier.padding(start = 12.dp),
                            )
                        },
                    )
                    FolioSettingRow(
                        title = "保持常亮",
                        icon = FolioIcons.Bright,
                        showDivider = false,
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                FolioPill(text = "开", selected = true, onClick = {})
                                Spacer(Modifier.size(6.dp))
                                FolioPill(text = "关", selected = false, onClick = {})
                            }
                        },
                    )
                }
                Spacer(Modifier.height(12.dp))
                FolioDialogCard(
                    title = "删除下载任务",
                    modifier = Modifier.fillMaxWidth(),
                    content = {
                        Text(
                            text = "将同时删除本地已下载的页面文件，此操作不可恢复。",
                            style = FolioTypography.Meta,
                            color = colors.textSecondary,
                        )
                    },
                    actions = {
                        FolioButton(
                            text = "取消",
                            onClick = {},
                            variant = FolioButtonVariant.Tonal,
                        )
                        FolioButton(
                            text = "删除",
                            onClick = {},
                        )
                    },
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = FolioIcons.Image,
                    contentDescription = null,
                    tint = colors.textTertiary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "FOLIO v2.0 · 朱砂 / 松绿 / 梅紫 / 蓝灰 / 玫红 / 琥珀",
                    style = FolioTypography.Kicker,
                    color = colors.textTertiary,
                )
            }
        }
    }
}

@Composable
private fun TableSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        FolioKicker(text = title)
        Spacer(Modifier.height(10.dp))
        content()
    }
}
