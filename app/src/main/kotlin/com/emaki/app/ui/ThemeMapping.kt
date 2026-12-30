package com.emaki.app.ui

import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.domain.settings.ThemeMode

fun ThemeMode.toFolioThemeMode(): FolioThemeMode = when (this) {
    ThemeMode.SYSTEM -> FolioThemeMode.System
    ThemeMode.PAPER -> FolioThemeMode.Paper
    ThemeMode.INK -> FolioThemeMode.Ink
    ThemeMode.BLACK -> FolioThemeMode.Black
}
