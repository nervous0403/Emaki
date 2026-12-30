package com.emaki.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.emaki.app.R
import com.emaki.core.designsystem.components.FolioButton
import com.emaki.core.designsystem.components.FolioDialog
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.domain.event.DailyEvent

@Composable
fun DailyEventDialog(
    event: DailyEvent,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    FolioDialog(
        onDismissRequest = onDismiss,
        modifier = modifier.testTag("daily_event_dialog"),
    ) {
        Text(
            text = stringResource(R.string.daily_event_title),
            style = FolioTypography.Section,
            color = colors.text,
            modifier = Modifier
                .semantics { heading() }
                .testTag("daily_event_title"),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = event.message,
            style = FolioTypography.Body,
            color = colors.textSecondary,
            modifier = Modifier.testTag("daily_event_message"),
        )
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FolioButton(
                text = stringResource(R.string.daily_event_confirm),
                onClick = onDismiss,
                modifier = Modifier.testTag("daily_event_confirm"),
            )
        }
    }
}
