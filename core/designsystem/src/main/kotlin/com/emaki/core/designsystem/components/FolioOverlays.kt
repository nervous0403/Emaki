package com.emaki.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.emaki.core.designsystem.theme.FolioLayout
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.hairlineBorder

@Composable
fun FolioSheetHandle(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .width(36.dp)
            .height(4.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(FolioTheme.colors.textTertiary.copy(alpha = 0.45f)),
    )
}

/** Compact / Medium bottom sheet with 24dp top corners and 36x4 handle. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolioSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    skipPartiallyExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = FolioTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = skipPartiallyExpanded)
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        shape = FolioShapes.SheetTop,
        containerColor = colors.surface,
        contentColor = colors.text,
        scrimColor = colors.scrim,
        dragHandle = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 9.dp, bottom = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                FolioSheetHandle()
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 30.dp),
            content = content,
        )
    }
}

/** Static sheet panel used for previews and the component gallery. */
@Composable
fun FolioSheetPanel(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = FolioTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(FolioShapes.SheetTop)
            .background(colors.surface)
            .hairlineBorder(colors.border, FolioShapes.SheetTop),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 9.dp, bottom = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            FolioSheetHandle()
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            content = content,
        )
    }
}

/** Expanded centered dialog shell, max width 480dp. */
@Composable
fun FolioDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = modifier
                .padding(horizontal = 24.dp)
                .widthIn(max = FolioLayout.Tablet.DialogMaxWidth)
                .fillMaxWidth()
                .clip(FolioShapes.Dialog)
                .background(FolioTheme.colors.surface)
                .hairlineBorder(FolioTheme.colors.border, FolioShapes.Dialog)
                .padding(20.dp),
            content = content,
        )
    }
}

/** Static dialog card used for previews and the component gallery. */
@Composable
fun FolioDialogCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = FolioTheme.colors
    Column(
        modifier = modifier
            .clip(FolioShapes.Dialog)
            .background(colors.surface)
            .hairlineBorder(colors.border, FolioShapes.Dialog)
            .padding(20.dp),
    ) {
        Text(
            text = title,
            style = FolioTypography.Section,
            color = colors.text,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(10.dp))
        content()
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
            content = actions,
        )
    }
}
