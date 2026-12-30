package com.emaki.core.designsystem.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmakiThemeTest {
    @Test
    fun paperSchemeIsLightAndUsesFixedBrandColors() {
        val scheme = FolioTokens.Paper.toMaterialColorScheme()
        assertFalse(scheme.background.luminance() < 0.5f)
        assertEquals(FolioTokens.Paper.background, scheme.background)
        assertEquals(FolioTokens.Paper.primary, scheme.primary)
        assertEquals(FolioTokens.Paper.card, scheme.surfaceContainer)
        assertEquals(FolioTokens.Paper.text, scheme.onBackground)
    }

    @Test
    fun inkBlackAndNightSchemesAreDark() {
        listOf(FolioTokens.Ink, FolioTokens.Black, FolioTokens.Night).forEach { palette ->
            val scheme = palette.toMaterialColorScheme()
            assertTrue(palette.isDark)
            assertTrue(scheme.background.luminance() < 0.5f)
            assertEquals(palette.background, scheme.background)
            assertEquals(palette.primary, scheme.primary)
        }
    }

    @Test
    fun nightPaletteExposesGlassTokens() {
        assertTrue(FolioTokens.Night.glass != Color.Transparent)
        assertTrue(FolioTokens.Night.glassBorder != Color.Transparent)
        assertEquals(Color.Transparent, FolioTokens.Paper.glass)
        assertEquals(Color.Transparent, FolioTokens.Ink.glass)
    }

    @Test
    fun palettesAreKeyedByTokensJsonThemeNames() {
        assertEquals(setOf("paper", "ink", "black", "night"), FolioTokens.palettes.keys)
        assertEquals(FolioTokens.Paper, FolioTokens.palettes.getValue("paper"))
        assertEquals(FolioTokens.Ink, FolioTokens.palettes.getValue("ink"))
        assertEquals(FolioTokens.Black, FolioTokens.palettes.getValue("black"))
        assertEquals(FolioTokens.Night, FolioTokens.palettes.getValue("night"))
    }

    @Test
    fun semanticColorDisciplineMatchesFolioRules() {
        listOf(FolioTokens.Paper, FolioTokens.Ink, FolioTokens.Black).forEach { palette ->
            assertEquals(palette.pine, palette.metaToneColor(FolioMetaTone.Pine))
            assertEquals(palette.plum, palette.metaToneColor(FolioMetaTone.Plum))
            assertEquals(palette.slate, palette.metaToneColor(FolioMetaTone.Slate))
            assertEquals(palette.rose, palette.metaToneColor(FolioMetaTone.Rose))
            // Amber is reserved for rating stars; progress bar is the only gradient.
            assertTrue(palette.star != palette.primary)
            assertTrue(palette.barFillFrom != palette.barFillTo)
        }
        assertTrue(FolioCategory.entries.all { it.color == FolioCategoryColors.getValue(it.tokenKey) })
        // Category stamps keep the ten legacy category hues plus local import.
        assertEquals(11, FolioCategory.entries.size)
    }
}
