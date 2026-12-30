package com.emaki.core.designsystem.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.emaki.core.designsystem.R
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.hairlineBorder
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** Relative date jump nodes shared by list and Library jump selectors. */
enum class FolioDateJumpNode(val param: String, @param:StringRes val labelRes: Int) {
    DAY_1("jump=1d", R.string.folio_date_jump_1d),
    DAY_3("jump=3d", R.string.folio_date_jump_3d),
    WEEK_1("jump=1w", R.string.folio_date_jump_1w),
    WEEK_2("jump=2w", R.string.folio_date_jump_2w),
    MONTH_1("jump=1m", R.string.folio_date_jump_1m),
    MONTH_6("jump=6m", R.string.folio_date_jump_6m),
    YEAR_1("jump=1y", R.string.folio_date_jump_1y),
    YEAR_2("jump=2y", R.string.folio_date_jump_2y),
}

sealed interface FolioDateJump {
    val param: String

    data class Relative(val node: FolioDateJumpNode) : FolioDateJump {
        override val param: String get() = node.param
    }

    data class Date(val isoDate: String) : FolioDateJump {
        override val param: String get() = "seek=$isoDate"
    }
}

/**
 * Reusable date/node jump dialog. Renders as a bottom sheet on Compact/Medium and as a centered
 * dialog on Expanded; validates the picked date against the site's gallery era range.
 */
@Composable
fun FolioDateJumpDialog(
    onConfirm: (FolioDateJump) -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    expanded: Boolean = false,
) {
    val colors = FolioTheme.colors
    var selectedNode by rememberSaveable { mutableStateOf(FolioDateJumpNode.DAY_1) }
    var dateMode by rememberSaveable { mutableStateOf(false) }
    var dateInput by rememberSaveable { mutableStateOf("") }
    var errorText by rememberSaveable { mutableStateOf<String?>(null) }
    val invalidMessage = stringResource(R.string.folio_date_jump_error_date)
    val rangeMessage = stringResource(R.string.folio_date_jump_error_range)

    fun submit() {
        if (dateMode) {
            val raw = dateInput.trim()
            val parsed = try {
                LocalDate.parse(raw)
            } catch (_: DateTimeParseException) {
                null
            }
            when {
                parsed == null -> errorText = invalidMessage
                parsed.isBefore(MIN_DATE) || parsed.isAfter(LocalDate.now()) -> errorText = rangeMessage
                else -> {
                    errorText = null
                    onConfirm(FolioDateJump.Date(parsed.toString()))
                }
            }
        } else {
            errorText = null
            onConfirm(FolioDateJump.Relative(selectedNode))
        }
    }

    val content: @Composable ColumnScope.() -> Unit = {
        Text(
            text = stringResource(R.string.folio_date_jump_title),
            style = FolioTypography.Section,
            color = colors.text,
        )
        Spacer(Modifier.height(10.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            FolioDateJumpNode.entries.forEach { node ->
                DateOptionRow(
                    label = stringResource(node.labelRes),
                    selected = !dateMode && selectedNode == node,
                    onClick = {
                        dateMode = false
                        selectedNode = node
                        errorText = null
                    },
                    modifier = Modifier.testTag("date_jump_node_${node.name}"),
                )
            }
            DateOptionRow(
                label = stringResource(R.string.folio_date_jump_pick_date),
                selected = dateMode,
                onClick = {
                    dateMode = true
                    errorText = null
                },
                modifier = Modifier.testTag("date_jump_mode_date"),
            )
        }
        if (dateMode) {
            Spacer(Modifier.height(8.dp))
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
                if (dateInput.isEmpty()) {
                    Text(
                        text = stringResource(R.string.folio_date_jump_date_placeholder),
                        style = FolioTypography.Body,
                        color = colors.textTertiary,
                    )
                }
                BasicTextField(
                    value = dateInput,
                    onValueChange = { value ->
                        dateInput = value.filter { it.isDigit() || it == '-' }.take(10)
                        errorText = null
                    },
                    singleLine = true,
                    textStyle = FolioTypography.Body.copy(color = colors.text),
                    cursorBrush = SolidColor(colors.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("date_jump_input"),
                )
            }
        }
        if (errorText != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = errorText.orEmpty(),
                style = FolioTypography.Meta,
                color = colors.rose,
                modifier = Modifier.testTag("date_jump_error"),
            )
        }
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        ) {
            FolioButton(
                text = stringResource(R.string.folio_jump_cancel),
                onClick = onDismissRequest,
                variant = FolioButtonVariant.Tonal,
                modifier = Modifier.testTag("date_jump_cancel"),
            )
            FolioButton(
                text = stringResource(R.string.folio_jump_confirm),
                onClick = { submit() },
                modifier = Modifier.testTag("date_jump_confirm"),
            )
        }
    }

    if (expanded) {
        FolioDialog(onDismissRequest = onDismissRequest, modifier = modifier, content = content)
    } else {
        FolioSheet(onDismissRequest = onDismissRequest, modifier = modifier, content = content)
    }
}

@Composable
private fun DateOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .border(
                    width = if (selected) 2.dp else 1.5.dp,
                    color = if (selected) colors.primary else colors.borderStrong,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(colors.primary),
                )
            }
        }
        Text(
            text = label,
            style = FolioTypography.Body.copy(
                fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.W600 else androidx.compose.ui.text.font.FontWeight.W400,
            ),
            color = if (selected) colors.text else colors.textSecondary,
        )
    }
}

private val MIN_DATE: LocalDate = LocalDate.of(2007, 3, 20)
