package com.emaki.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.HairlineBorder

data class FolioTabItem(
    val label: String,
    val count: String? = null,
    val testTag: String? = null,
)

@Composable
fun FolioTabs(
    tabs: List<FolioTabItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 20.dp,
) {
    val colors = FolioTheme.colors
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = horizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            tabs.forEachIndexed { index, tab ->
                val selected = index == selectedIndex
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .then(if (tab.testTag != null) Modifier.testTag(tab.testTag) else Modifier)
                        .selectable(
                            selected = selected,
                            role = Role.Tab,
                            onClick = { onSelect(index) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = tab.label,
                            style = FolioTypography.Label.copy(
                                fontSize = 13.5.sp,
                                fontWeight = if (selected) FontWeight.W700 else FontWeight.W500,
                            ),
                            color = if (selected) colors.text else colors.textTertiary,
                            maxLines = 1,
                        )
                        if (tab.count != null) {
                            Text(
                                text = tab.count,
                                style = FolioTypography.Kicker.copy(
                                    fontSize = 9.5.sp,
                                    letterSpacing = 0.sp,
                                ),
                                color = if (selected) colors.primary else colors.textTertiary,
                                maxLines = 1,
                            )
                        }
                    }
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(2.dp)
                                .background(
                                    color = colors.primary,
                                    shape = RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp),
                                ),
                        )
                    }
                }
            }
        }
        HorizontalDivider(thickness = HairlineBorder.Width, color = colors.border)
    }
}
