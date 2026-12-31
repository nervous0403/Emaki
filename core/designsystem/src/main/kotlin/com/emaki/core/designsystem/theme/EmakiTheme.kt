package com.emaki.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

enum class FolioThemeMode {
    /** Follow system dark mode: light → Paper, dark → Ink. */
    System,
    Paper,
    Ink,
    Black,
}

val LocalFolioColors = staticCompositionLocalOf { FolioTokens.Paper }

object FolioTheme {
    val colors: FolioColors
        @Composable
        @ReadOnlyComposable
        get() = LocalFolioColors.current
}

/**
 * Emaki application theme. Folio brand colors are fixed; Material You dynamic color is intentionally not supported.
 */
@Composable
fun EmakiTheme(
    themeMode: FolioThemeMode = FolioThemeMode.System,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val colors = when (themeMode) {
        FolioThemeMode.System -> if (systemDark) FolioTokens.Ink else FolioTokens.Paper
        FolioThemeMode.Paper -> FolioTokens.Paper
        FolioThemeMode.Ink -> FolioTokens.Ink
        FolioThemeMode.Black -> FolioTokens.Black
    }
    ProvideFolioColors(colors, content)
}

/** Reader-only Night theme, independent of the application theme. */
@Composable
fun EmakiReaderTheme(content: @Composable () -> Unit) {
    ProvideFolioColors(FolioTokens.Night, content)
}

@Composable
private fun ProvideFolioColors(
    colors: FolioColors,
    content: @Composable () -> Unit,
) {
    ProvideFolioDensity {
        CompositionLocalProvider(LocalFolioColors provides colors) {
            MaterialTheme(
                colorScheme = colors.toMaterialColorScheme(),
                typography = FolioTypography.toMaterialTypography(),
                content = content,
            )
        }
    }
}

internal fun FolioColors.toMaterialColorScheme(): ColorScheme =
    if (isDark) {
        darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primarySoft,
            onPrimaryContainer = text,
            secondary = pine,
            onSecondary = onPrimary,
            secondaryContainer = pineSoft,
            onSecondaryContainer = text,
            tertiary = plum,
            onTertiary = onPrimary,
            tertiaryContainer = plumSoft,
            onTertiaryContainer = text,
            background = background,
            onBackground = text,
            surface = surface,
            onSurface = text,
            surfaceVariant = card2,
            onSurfaceVariant = textSecondary,
            outline = borderStrong,
            outlineVariant = border,
            error = error,
            onError = onPrimary,
            errorContainer = roseSoft,
            onErrorContainer = text,
            scrim = scrim,
            surfaceContainer = card,
            surfaceContainerHigh = card2,
            surfaceContainerHighest = card3,
            surfaceContainerLow = surface,
            surfaceContainerLowest = background,
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primarySoft,
            onPrimaryContainer = text,
            secondary = pine,
            onSecondary = onPrimary,
            secondaryContainer = pineSoft,
            onSecondaryContainer = text,
            tertiary = plum,
            onTertiary = onPrimary,
            tertiaryContainer = plumSoft,
            onTertiaryContainer = text,
            background = background,
            onBackground = text,
            surface = surface,
            onSurface = text,
            surfaceVariant = card2,
            onSurfaceVariant = textSecondary,
            outline = borderStrong,
            outlineVariant = border,
            error = error,
            onError = onPrimary,
            errorContainer = roseSoft,
            onErrorContainer = text,
            scrim = scrim,
            surfaceContainer = card,
            surfaceContainerHigh = card2,
            surfaceContainerHighest = card3,
            surfaceContainerLow = surface,
            surfaceContainerLowest = background,
        )
    }
