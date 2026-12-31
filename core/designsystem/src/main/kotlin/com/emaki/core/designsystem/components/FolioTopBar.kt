package com.emaki.core.designsystem.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.emaki.core.designsystem.R
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioLayout
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTouchTarget
import com.emaki.core.designsystem.theme.FolioTypography

/**
 * Shell-provided action that opens the navigation drawer from top-level destinations.
 * Null in rail layouts and on pushed pages (which render their own back/close leading icon).
 */
val LocalDrawerMenuAction = compositionLocalOf<(() -> Unit)?> { null }

// Fused leading-icon alignment: the 48dp button's 24dp glyph is centered on the 32dp row-icon
// column (page margin + 16dp) and the title starts on the row text column (page margin + 44dp).
private val FusedLeadingShift = (-8).dp
private val FusedTitleGap = 4.dp

/** Leading menu affordance for drawer navigation; borderless like the pushed-page back button. */
@Composable
fun FolioDrawerMenuButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FolioIconButton(
        icon = FolioIcons.Menu,
        contentDescription = stringResource(R.string.folio_open_drawer),
        onClick = onClick,
        modifier = modifier,
    )
}

@Composable
fun FolioKicker(
    text: String,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(colors.primary),
        )
        Text(
            text = text.uppercase(),
            style = FolioTypography.Kicker,
            color = colors.textTertiary,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FolioTopBar(
    title: String?,
    modifier: Modifier = Modifier,
    kicker: String? = null,
    titleStyle: TextStyle = FolioTypography.Display,
    titleMarquee: Boolean = false,
    navigation: (@Composable () -> Unit)? = null,
    showDrawerMenu: Boolean = true,
    startPadding: Dp = FolioLayout.Phone.PageMargin,
    titleModifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val drawerMenu = if (showDrawerMenu && navigation == null) LocalDrawerMenuAction.current else null
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = startPadding, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            if (kicker != null) {
                FolioKicker(text = kicker)
                if (title != null) {
                    Spacer(Modifier.height(4.dp))
                }
            }
            if (title != null) {
                // Leading navigation (back/close) and the drawer menu are fused into the title
                // line so the kicker keeps the page margin and the glyph reads as the title's mark.
                val hasLeading = navigation != null || drawerMenu != null
                // Reserve the leading-button height even without a leading icon so the title
                // baseline matches pages that do render a drawer menu or back button.
                Row(
                    modifier = Modifier
                        .heightIn(min = FolioTouchTarget.Recommended)
                        .then(if (hasLeading) Modifier.offset(x = FusedLeadingShift) else Modifier),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (navigation != null) {
                        navigation()
                        Spacer(Modifier.width(FusedTitleGap))
                    } else if (drawerMenu != null) {
                        FolioDrawerMenuButton(
                            onClick = drawerMenu,
                            modifier = Modifier.testTag("nav_drawer_open"),
                        )
                        Spacer(Modifier.width(FusedTitleGap))
                    }
                    FolioTopBarTitle(
                        title = title,
                        style = titleStyle,
                        marquee = titleMarquee,
                        modifier = titleModifier.weight(1f),
                    )
                }
            } else if (navigation != null) {
                navigation()
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            content = actions,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolioTopBarTitle(
    title: String,
    style: TextStyle,
    marquee: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    val headingModifier = Modifier.semantics { heading() }
    if (marquee) {
        Text(
            text = title,
            style = style,
            color = colors.text,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            modifier = modifier
                .basicMarquee(iterations = Int.MAX_VALUE)
                .then(headingModifier),
        )
    } else {
        Text(
            text = title,
            style = style,
            color = colors.text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier.then(headingModifier),
        )
    }
}
