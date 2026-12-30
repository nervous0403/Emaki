package com.emaki.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.emaki.core.designsystem.R
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.hairlineBorder

/**
 * Reusable jump-to-page overlay. Renders as a bottom sheet on Compact/Medium and as a centered
 * dialog on Expanded; rejects non-positive or out-of-range page numbers inline.
 */
@Composable
fun FolioJumpPageDialog(
    onConfirm: (Int) -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    maxPage: Int? = null,
    expanded: Boolean = false,
) {
    val colors = FolioTheme.colors
    var input by rememberSaveable { mutableStateOf("") }
    var errorText by rememberSaveable { mutableStateOf<String?>(null) }
    val invalidMessage = stringResource(R.string.folio_jump_error_invalid)
    val rangeHint = maxPage?.let { stringResource(R.string.folio_jump_range_hint, it) }
    val rangeMessage = maxPage?.let { stringResource(R.string.folio_jump_error_range, it) }

    fun submit() {
        val page = input.trim().toIntOrNull()
        errorText = when {
            page == null || page < 1 -> invalidMessage
            maxPage != null && maxPage > 0 && page > maxPage -> rangeMessage
            else -> null
        }
        if (errorText == null && page != null) {
            onConfirm(page)
        }
    }

    val content: @Composable ColumnScope.() -> Unit = {
        Text(
            text = stringResource(R.string.folio_jump_title),
            style = FolioTypography.Section,
            color = colors.text,
        )
        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(FolioShapes.Md)
                .background(colors.card)
                .hairlineBorder(
                    if (errorText != null) colors.rose else colors.border,
                    FolioShapes.Md,
                )
                .padding(horizontal = 13.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (input.isEmpty()) {
                Text(
                    text = stringResource(R.string.folio_jump_placeholder),
                    style = FolioTypography.Body,
                    color = colors.textTertiary,
                )
            }
            BasicTextField(
                value = input,
                onValueChange = { value ->
                    input = value.filter { it.isDigit() }.take(6)
                    errorText = null
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                textStyle = FolioTypography.Body.copy(color = colors.text),
                cursorBrush = SolidColor(colors.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("jump_page_input"),
            )
        }
        if (maxPage != null && maxPage > 0) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = rangeHint.orEmpty(),
                style = FolioTypography.Meta,
                color = colors.textTertiary,
            )
        }
        if (errorText != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = errorText.orEmpty(),
                style = FolioTypography.Meta,
                color = colors.rose,
                modifier = Modifier.testTag("jump_page_error"),
            )
        }
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(
                8.dp,
                Alignment.End,
            ),
        ) {
            FolioButton(
                text = stringResource(R.string.folio_jump_cancel),
                onClick = onDismissRequest,
                variant = FolioButtonVariant.Tonal,
                modifier = Modifier.testTag("jump_page_cancel"),
            )
            FolioButton(
                text = stringResource(R.string.folio_jump_confirm),
                onClick = { submit() },
                modifier = Modifier.testTag("jump_page_confirm"),
            )
        }
    }

    if (expanded) {
        FolioDialog(onDismissRequest = onDismissRequest, modifier = modifier, content = content)
    } else {
        FolioSheet(onDismissRequest = onDismissRequest, modifier = modifier, content = content)
    }
}
