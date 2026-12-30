package com.emaki.core.designsystem.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WCAG 2.1 contrast audit for the Folio palettes. Core reading pairs must meet AA (4.5:1);
 * brand accents must clear the 3:1 non-text/large-text threshold. Known brand-token exceptions
 * (Paper onPrimary 4.02:1, star 2.61:1 on paper) are recorded in the E8-02 checklist.
 */
class ContrastCheckTest {
    private val appThemes = listOf("paper", "ink", "black")

    @Test
    fun coreTextPairsMeetAa() {
        FolioTokens.palettes.forEach { (name, colors) ->
            assertAtLeast(name, "text on background", colors.text, colors.background, 4.5)
            assertAtLeast(name, "text on card", colors.text, colors.card, 4.5)
            assertAtLeast(name, "text on surface", colors.text, colors.surface, 4.5)
        }
    }

    @Test
    fun secondaryTextPairsMeetAa() {
        FolioTokens.palettes.forEach { (name, colors) ->
            assertAtLeast(name, "textSecondary on background", colors.textSecondary, colors.background, 4.5)
            assertAtLeast(name, "textSecondary on card", colors.textSecondary, colors.card, 4.5)
            assertAtLeast(name, "textSecondary on surface", colors.textSecondary, colors.surface, 4.5)
        }
    }

    @Test
    fun errorTextMeetsAaOnBackgrounds() {
        appThemes.forEach { name ->
            val colors = FolioTokens.palettes.getValue(name)
            assertAtLeast(name, "error on background", colors.error, colors.background, 4.5)
            assertAtLeast(name, "error on card", colors.error, colors.card, 4.5)
        }
    }

    @Test
    fun semanticAccentsMeetNonTextOrLargeTextThreshold() {
        appThemes.forEach { name ->
            val colors = FolioTokens.palettes.getValue(name)
            listOf(
                "primary" to colors.primary,
                "pine" to colors.pine,
                "plum" to colors.plum,
                "slate" to colors.slate,
                "rose" to colors.rose,
                "error" to colors.error,
            ).forEach { (slot, color) ->
                assertAtLeast(name, "$slot on background", color, colors.background, 3.0)
            }
        }
    }

    @Test
    fun tertiaryMetaTextStaysAtLeastThreeToOne() {
        appThemes.forEach { name ->
            val colors = FolioTokens.palettes.getValue(name)
            assertAtLeast(name, "textTertiary on background", colors.textTertiary, colors.background, 3.0)
            assertAtLeast(name, "textTertiary on card", colors.textTertiary, colors.card, 3.0)
        }
    }

    @Test
    fun primaryButtonLabelContrastStaysCloseToAa() {
        appThemes.forEach { name ->
            val colors = FolioTokens.palettes.getValue(name)
            val minimum = if (name == "paper") 4.0 else 4.5
            assertAtLeast(name, "onPrimary on primary", colors.onPrimary, colors.primary, minimum)
        }
    }

    private fun assertAtLeast(theme: String, pair: String, foreground: Color, background: Color, minimum: Double) {
        val actual = contrast(foreground, background)
        assertTrue("$theme $pair contrast $actual < $minimum", actual >= minimum)
    }

    private fun contrast(foreground: Color, background: Color): Double {
        val first = luminance(foreground)
        val second = luminance(background)
        return (max(first, second) + 0.05) / (min(first, second) + 0.05)
    }

    private fun luminance(color: Color): Double {
        fun channel(value: Float): Double {
            val v = value.toDouble()
            return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
    }
}
