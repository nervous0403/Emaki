package com.emaki.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emaki.core.designsystem.R
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography

data class FolioSelectionAction(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit,
    val danger: Boolean = false,
    val enabled: Boolean = true,
    val testTag: String? = null,
)

/** Compact bottom selection dock (ink surface): count + select-all/clear + icon actions. */
@Composable
fun FolioSelectionDock(
    selectedCount: Int,
    actions: List<FolioSelectionAction>,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    modifier: Modifier = Modifier,
    allSelected: Boolean = false,
) {
    val colors = FolioTheme.colors
    val background = colors.text
    val content = colors.background
    val dangerColor = if (colors.isDark) colors.rose else Color(0xFFFF8A68)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(background)
            .padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 6.dp)
            .testTag("folio_selection_dock"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.folio_selection_count, selectedCount),
                style = FolioTypography.Label.copy(fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp),
                color = content,
                maxLines = 1,
                modifier = Modifier.testTag("selection_dock_count"),
            )
            Spacer(Modifier.weight(1f))
            SelectionLink(
                text = stringResource(
                    if (allSelected) R.string.folio_selection_clear else R.string.folio_selection_select_all,
                ),
                color = content.copy(alpha = 0.7f),
                onClick = if (allSelected) onClearSelection else onSelectAll,
                testTag = "selection_dock_select_all",
            )
            SelectionLink(
                text = stringResource(R.string.folio_selection_clear),
                color = content.copy(alpha = 0.7f),
                onClick = onClearSelection,
                testTag = "selection_dock_clear",
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            actions.forEach { action ->
                val accent = if (action.danger) dangerColor else colors.primary
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = action.enabled, role = Role.Button, onClick = action.onClick)
                        .padding(vertical = 6.dp)
                        .then(
                            if (action.testTag != null) {
                                Modifier.testTag(action.testTag)
                            } else {
                                Modifier
                            },
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = action.icon,
                        contentDescription = null,
                        tint = if (action.enabled) accent else accent.copy(alpha = 0.4f),
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = action.label,
                        style = FolioTypography.Micro.copy(
                            fontSize = 9.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = if (action.enabled) content else content.copy(alpha = 0.5f),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Wide-layout selection context bar replacing the top bar while selecting. */
@Composable
fun FolioSelectionBar(
    selectedCount: Int,
    actions: List<FolioSelectionAction>,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onExitSelection: () -> Unit,
    modifier: Modifier = Modifier,
    allSelected: Boolean = false,
) {
    val colors = FolioTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(colors.surface)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        FolioIconButton(
            icon = FolioIcons.Close,
            contentDescription = stringResource(R.string.folio_selection_exit),
            onClick = onExitSelection,
            modifier = Modifier.testTag("selection_bar_exit"),
        )
        Text(
            text = stringResource(R.string.folio_selection_count, selectedCount),
            style = FolioTypography.CardTitle,
            color = colors.text,
            maxLines = 1,
            modifier = Modifier
                .padding(start = 6.dp)
                .weight(1f)
                .testTag("selection_bar_count"),
        )
        SelectionLink(
            text = stringResource(
                if (allSelected) R.string.folio_selection_clear else R.string.folio_selection_select_all,
            ),
            color = colors.textSecondary,
            onClick = if (allSelected) onClearSelection else onSelectAll,
            testTag = "selection_bar_select_all",
        )
        actions.forEach { action ->
            val accent = if (action.danger) colors.rose else colors.primary
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .height(40.dp)
                    .clip(FolioShapes.Pill)
                    .clickable(enabled = action.enabled, role = Role.Button, onClick = action.onClick)
                    .padding(horizontal = 10.dp)
                    .then(
                        if (action.testTag != null) {
                            Modifier.testTag(action.testTag)
                        } else {
                            Modifier
                        },
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = action.icon,
                    contentDescription = null,
                    tint = if (action.enabled) accent else accent.copy(alpha = 0.4f),
                    modifier = Modifier.size(17.dp),
                )
                Text(
                    text = action.label,
                    style = FolioTypography.Label,
                    color = if (action.enabled) accent else accent.copy(alpha = 0.4f),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SelectionLink(
    text: String,
    color: Color,
    onClick: () -> Unit,
    testTag: String,
) {
    Text(
        text = text,
        style = FolioTypography.Label.copy(fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp),
        color = color,
        maxLines = 1,
        modifier = Modifier
            .heightIn(min = 40.dp)
            .clip(FolioShapes.Pill)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp)
            .testTag(testTag),
    )
}
