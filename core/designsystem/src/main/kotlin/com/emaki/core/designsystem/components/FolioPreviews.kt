package com.emaki.core.designsystem.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.emaki.core.designsystem.theme.FolioThemeMode

@Preview(name = "Folio Gallery · Paper", widthDp = 390, heightDp = 1680, showBackground = true)
@Composable
private fun FolioGalleryPaperPreview() {
    FolioComponentGallery(themeMode = FolioThemeMode.Paper)
}

@Preview(name = "Folio Gallery · Ink", widthDp = 390, heightDp = 1680, showBackground = true)
@Composable
private fun FolioGalleryInkPreview() {
    FolioComponentGallery(themeMode = FolioThemeMode.Ink)
}

@Preview(name = "Folio Gallery · Black", widthDp = 390, heightDp = 1680, showBackground = true)
@Composable
private fun FolioGalleryBlackPreview() {
    FolioComponentGallery(themeMode = FolioThemeMode.Black)
}
