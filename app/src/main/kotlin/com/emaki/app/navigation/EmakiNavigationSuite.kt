package com.emaki.app.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emaki.app.BuildConfig
import com.emaki.app.R
import com.emaki.core.designsystem.components.FolioKicker
import com.emaki.core.designsystem.components.LocalDrawerMenuAction
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.HairlineBorder
import kotlinx.coroutines.launch

private val DrawerWidth = 312.dp

@Composable
fun EmakiNavigationSuite(
    items: List<EmakiNavItem>,
    selectedKey: EmakiNavKey,
    onSelect: (EmakiNavKey) -> Unit,
    compact: Boolean,
    modifier: Modifier = Modifier,
    topLevelDestination: Boolean = true,
    content: @Composable () -> Unit,
) {
    if (compact) {
        EmakiDrawerNavigation(
            selectedKey = selectedKey,
            onSelect = onSelect,
            topLevelDestination = topLevelDestination,
            modifier = modifier,
            content = content,
        )
    } else {
        EmakiRailNavigation(
            items = items,
            selectedKey = selectedKey,
            onSelect = onSelect,
            modifier = modifier,
            content = content,
        )
    }
}

@Composable
private fun EmakiDrawerNavigation(
    selectedKey: EmakiNavKey,
    onSelect: (EmakiNavKey) -> Unit,
    topLevelDestination: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = FolioTheme.colors
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val openDrawer: () -> Unit = remember(drawerState, scope) {
        { scope.launch { drawerState.open() } }
    }
    val selectAndClose: (EmakiNavKey) -> Unit = { key ->
        onSelect(key)
        scope.launch { drawerState.close() }
    }
    CompositionLocalProvider(
        LocalDrawerMenuAction provides if (topLevelDestination) openDrawer else null,
    ) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = topLevelDestination,
            scrimColor = colors.scrim,
            drawerContent = {
                EmakiDrawerPanel(
                    selectedKey = selectedKey,
                    onSelect = selectAndClose,
                )
            },
            modifier = modifier,
        ) {
            content()
            // Back closes the open drawer before the shell's own back handler runs.
            BackHandler(enabled = drawerState.isOpen) {
                scope.launch { drawerState.close() }
            }
        }
    }
}

@Composable
private fun EmakiDrawerPanel(
    selectedKey: EmakiNavKey,
    onSelect: (EmakiNavKey) -> Unit,
) {
    val colors = FolioTheme.colors
    Surface(
        color = colors.surface,
        contentColor = colors.text,
        shape = RectangleShape,
        modifier = Modifier
            .width(DrawerWidth)
            .fillMaxHeight()
            .testTag("nav_drawer"),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                DrawerBrandHeader()
                HorizontalDivider(thickness = HairlineBorder.Width, color = colors.border)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                ) {
                    TopLevelNavGroups.forEach { group ->
                        FolioKicker(
                            text = stringResource(group.labelRes),
                            modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
                        )
                        group.items.forEach { item ->
                            EmakiDrawerItem(
                                item = item,
                                selected = item.key == selectedKey,
                                onClick = { onSelect(item.key) },
                            )
                        }
                    }
                }
                HorizontalDivider(thickness = HairlineBorder.Width, color = colors.border)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        style = FolioTypography.Mono.copy(fontSize = 9.sp, letterSpacing = 0.6.sp),
                        color = colors.textTertiary,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(HairlineBorder.Width)
                    .fillMaxHeight()
                    .background(colors.border),
            )
        }
    }
}

@Composable
private fun DrawerBrandHeader() {
    val colors = FolioTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DrawerBrandMark()
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(R.string.app_name),
                style = FolioTypography.Section,
                color = colors.text,
            )
            FolioKicker(text = stringResource(R.string.placeholder_kicker))
        }
    }
}

/** Brand mark of the drawer header: paper tile + vermilion seal-E, tinted by the active theme. */
@Composable
private fun DrawerBrandMark(modifier: Modifier = Modifier) {
    val colors = FolioTheme.colors
    Canvas(modifier = modifier.size(40.dp)) {
        val u = size.width / 108f
        drawRoundRect(color = colors.background, cornerRadius = CornerRadius(12.dp.toPx()))
        val borderWidth = HairlineBorder.Width.toPx()
        drawRoundRect(
            color = colors.border,
            topLeft = Offset(borderWidth / 2f, borderWidth / 2f),
            size = Size(size.width - borderWidth, size.height - borderWidth),
            cornerRadius = CornerRadius(12.dp.toPx() - borderWidth / 2f),
            style = Stroke(width = borderWidth),
        )
        rotate(degrees = -4f) {
            drawRoundRect(
                color = colors.primary,
                topLeft = Offset(36f * u, 36f * u),
                size = Size(36f * u, 36f * u),
                cornerRadius = CornerRadius(5f * u),
            )
            drawRoundRect(
                color = colors.onPrimary,
                topLeft = Offset(39.3f * u, 39.3f * u),
                size = Size(29.4f * u, 29.4f * u),
                cornerRadius = CornerRadius(3f * u),
                style = Stroke(width = 1.5f * u),
            )
            val barRadius = CornerRadius(1.2f * u)
            drawRoundRect(colors.onPrimary, Offset(46.5f * u, 45.5f * u), Size(5f * u, 20f * u), barRadius)
            drawRoundRect(colors.onPrimary, Offset(46.5f * u, 45.5f * u), Size(16f * u, 4.4f * u), barRadius)
            drawRoundRect(colors.onPrimary, Offset(46.5f * u, 53.3f * u), Size(12.5f * u, 4.2f * u), barRadius)
            drawRoundRect(colors.onPrimary, Offset(46.5f * u, 61.1f * u), Size(16f * u, 4.4f * u), barRadius)
        }
    }
}

@Composable
private fun EmakiDrawerItem(
    item: EmakiNavItem,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = FolioTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) colors.card2 else Color.Transparent)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .testTag("nav_item_${item.testId}")
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = item.icon,
            contentDescription = null,
            tint = if (selected) colors.primary else colors.textTertiary,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = stringResource(item.labelRes),
            style = FolioTypography.Body.copy(
                fontWeight = if (selected) FontWeight.W700 else FontWeight.W500,
            ),
            color = if (selected) colors.text else colors.textSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun EmakiRailNavigation(
    items: List<EmakiNavItem>,
    selectedKey: EmakiNavKey,
    onSelect: (EmakiNavKey) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    EmakiScrollableRailNavigation(
        items = items,
        selectedKey = selectedKey,
        onSelect = onSelect,
        modifier = modifier,
        content = content,
    )
}

private val RailWidth = 54.dp

@Composable
private fun EmakiScrollableRailNavigation(
    items: List<EmakiNavItem>,
    selectedKey: EmakiNavKey,
    onSelect: (EmakiNavKey) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = FolioTheme.colors
    Row(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        Surface(
            color = colors.background,
            contentColor = colors.text,
            modifier = Modifier
                .fillMaxHeight()
                .width(RailWidth),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items.forEach { item ->
                    val selected = item.key == selectedKey
                    Column(
                        modifier = Modifier
                            .width(RailWidth - 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(item.key) })
                            .testTag("nav_item_${item.testId}")
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 40.dp, height = 28.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (selected) colors.primarySoft else Color.Transparent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = null,
                                tint = if (selected) colors.primary else colors.textTertiary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Text(
                            text = stringResource(item.labelRes),
                            style = FolioTypography.Meta.copy(
                                fontSize = 8.sp,
                                lineHeight = 10.sp,
                                fontWeight = if (selected) FontWeight.W700 else FontWeight.W500,
                            ),
                            color = if (selected) colors.primary else colors.textTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(colors.border),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            content()
        }
    }
}
