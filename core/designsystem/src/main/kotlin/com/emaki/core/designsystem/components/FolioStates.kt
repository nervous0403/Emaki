package com.emaki.core.designsystem.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography

@Composable
fun FolioEmptyState(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    message: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val colors = FolioTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier.size(40.dp),
        )
        Text(
            text = title,
            style = FolioTypography.Section,
            color = colors.text,
            textAlign = TextAlign.Center,
        )
        if (message != null) {
            Text(
                text = message,
                style = FolioTypography.Meta,
                color = colors.textTertiary,
                textAlign = TextAlign.Center,
            )
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(6.dp))
            FolioButton(
                text = actionLabel,
                onClick = onAction,
                variant = FolioButtonVariant.Tonal,
            )
        }
    }
}

@Composable
fun FolioErrorState(
    title: String,
    retryLabel: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    message: String? = null,
    icon: ImageVector = FolioIcons.Refresh,
) {
    val colors = FolioTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.rose,
            modifier = Modifier.size(40.dp),
        )
        Text(
            text = title,
            style = FolioTypography.Section,
            color = colors.text,
            textAlign = TextAlign.Center,
        )
        if (message != null) {
            Text(
                text = message,
                style = FolioTypography.Meta,
                color = colors.textTertiary,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(6.dp))
        FolioButton(
            text = retryLabel,
            onClick = onRetry,
            variant = FolioButtonVariant.Tonal,
        )
    }
}
