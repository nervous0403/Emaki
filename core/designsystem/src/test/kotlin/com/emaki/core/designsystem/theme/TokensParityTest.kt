package com.emaki.core.designsystem.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TokensParityTest {
    private val tokens: JsonObject = loadTokens()

    @Test
    fun themePalettesMatchTokensJson() {
        val themes = tokens.obj("themes")
        assertEquals(themes.keys, FolioTokens.palettes.keys)

        themes.forEach { (themeKey, themeElement) ->
            val palette = FolioTokens.palettes.getValue(themeKey)
            val jsonTheme = themeElement.jsonObject
            val actual = palette.colorSlots()
            val expectedKeys = jsonTheme.keys - setOf("label", "cardShadow", "shadow")

            jsonTheme.forEach { (slot, value) ->
                val raw = value.jsonPrimitive.content
                when (slot) {
                    "label" -> Unit
                    "cardShadow", "shadow" -> if (slot == "cardShadow") {
                        assertEquals("$themeKey cardShadow elevation flag", raw != "none", palette.hasElevation)
                    }
                    else -> {
                        val actualColor = actual[slot] ?: error("No Kotlin token for $themeKey.$slot")
                        assertEquals("$themeKey.$slot = $raw", parseColor(raw), actualColor)
                    }
                }
            }
            if (themeKey == "night") {
                assertTrue("night color slots are all mapped", actual.keys.containsAll(expectedKeys))
            } else {
                val allowedExtra = setOf("glass", "glassBorder") - expectedKeys
                assertEquals("$themeKey color slot keys", expectedKeys, actual.keys - allowedExtra)
            }
        }
    }

    @Test
    fun categoryColorsMatchTokensJson() {
        val jsonCategories = tokens.obj("categoryColors")
        assertEquals(jsonCategories.keys, FolioCategoryColors.keys)
        jsonCategories.forEach { (key, value) ->
            assertEquals(key, parseColor(value.jsonPrimitive.content), FolioCategoryColors.getValue(key))
        }
        assertEquals(
            FolioCategory.entries.map { it.tokenKey }.toSet(),
            jsonCategories.keys,
        )
    }

    @Test
    fun typographyMatchesTokensJson() {
        val jsonTypography = tokens.obj("typography")
        val styles = mapOf(
            "display" to FolioTypography.Display,
            "title" to FolioTypography.Title,
            "section" to FolioTypography.Section,
            "cardTitle" to FolioTypography.CardTitle,
            "body" to FolioTypography.Body,
            "label" to FolioTypography.Label,
            "meta" to FolioTypography.Meta,
            "kicker" to FolioTypography.Kicker,
            "mono" to FolioTypography.Mono,
            "tag" to FolioTypography.Tag,
            "micro" to FolioTypography.Micro,
        )
        assertEquals(jsonTypography.keys, styles.keys)

        jsonTypography.forEach { (name, element) ->
            val spec = element.jsonObject
            val style = styles.getValue(name)
            assertEquals("$name size", spec.prim("size").content.toFloat(), style.fontSize.value, 0.001f)
            assertEquals("$name lineHeight", spec.prim("lineHeight").content.toFloat(), style.lineHeight.value, 0.001f)
            assertEquals("$name weight", spec.prim("weight").content.toInt(), style.fontWeight?.weight)
            val expectedFamily = when (spec.prim("family").content) {
                "serif" -> FontFamily.Serif
                "sans" -> FontFamily.SansSerif
                "mono" -> FontFamily.Monospace
                else -> error("Unknown family for $name")
            }
            assertEquals("$name family", expectedFamily, style.fontFamily)
            val expectedSpacing = spec["letterSpacing"]?.jsonPrimitive?.content?.toFloat() ?: 0f
            val actualSpacing = style.letterSpacing.value.takeUnless { it.isNaN() } ?: 0f
            assertEquals("$name letterSpacing", expectedSpacing, actualSpacing, 0.001f)
            if (spec["tabularNums"]?.jsonPrimitive?.content == "true") {
                assertTrue("$name tabularNums", style.fontFeatureSettings?.contains("tnum") == true)
            }
        }

        assertEquals(28f, FolioTypography.DisplayTablet.fontSize.value, 0.001f)
        assertEquals(36f, FolioTypography.DisplayTablet.lineHeight.value, 0.001f)
        assertEquals(21f, FolioTypography.TitlePhone.fontSize.value, 0.001f)
        assertEquals(28f, FolioTypography.TitlePhone.lineHeight.value, 0.001f)
    }

    @Test
    fun shapesMatchTokensJson() {
        val shape = tokens.obj("shape")
        assertEquals(shape.keys, FolioShapes.corners.keys)
        shape.forEach { (key, value) ->
            assertEquals("shape.$key", value.jsonPrimitive.content.toFloat(), FolioShapes.corners.getValue(key), 0.001f)
        }
    }

    @Test
    fun spacingMatchesTokensJson() {
        val spacing = tokens.arr("spacing").map { it.jsonPrimitive.content.toFloat() }
        assertEquals(spacing, FolioSpacing.all)
    }

    @Test
    fun borderAndTouchTargetsMatchTokensJson() {
        assertEquals(tokens.prim("borderWidth").content.toInt(), FolioTokens.BorderWidthDp)
        assertEquals(tokens.prim("borderWidth").content.toFloat(), HairlineBorder.Width.value, 0.001f)

        val touch = tokens.obj("touchTarget")
        assertEquals(touch.prim("iconButton").content.toFloat(), FolioTouchTarget.IconButton.value, 0.001f)
        assertEquals(touch.prim("button").content.toFloat(), FolioTouchTarget.Button.value, 0.001f)
        assertEquals(touch.prim("min").content.toFloat(), FolioTouchTarget.Min.value, 0.001f)
        assertEquals(touch.prim("recommended").content.toFloat(), FolioTouchTarget.Recommended.value, 0.001f)
        assertTrue(FolioTouchTarget.IconButton.value >= FolioTouchTarget.Min.value)
        assertTrue(FolioTouchTarget.Button.value >= FolioTouchTarget.Min.value)
    }

    @Test
    fun layoutMatchesTokensJson() {
        val layout = tokens.obj("layout")
        val phone = layout.obj("phone")
        assertEquals(phone.prim("pageMargin").content.toFloat(), FolioLayout.Phone.PageMargin.value, 0.001f)
        assertEquals(phone.prim("gridColumns").content.toInt(), FolioLayout.Phone.GridColumns)
        assertEquals(phone.prim("bottomNavHeight").content.toFloat(), FolioLayout.Phone.BottomNavHeight.value, 0.001f)
        assertEquals(phone.prim("fab").content.toFloat(), FolioLayout.Phone.FabSize.value, 0.001f)

        val tablet = layout.obj("tablet")
        assertEquals(tablet.prim("pageMargin").content.toFloat(), FolioLayout.Tablet.PageMargin.value, 0.001f)
        assertEquals(tablet.prim("railWidth").content.toFloat(), FolioLayout.Tablet.RailWidth.value, 0.001f)
        assertEquals(tablet.prim("listPaneWidth").content.toFloat(), FolioLayout.Tablet.ListPaneWidth.value, 0.001f)
        assertEquals(tablet.prim("settingsListWidth").content.toFloat(), FolioLayout.Tablet.SettingsListWidth.value, 0.001f)
        assertEquals(tablet.prim("contentMaxWidth").content.toFloat(), FolioLayout.Tablet.ContentMaxWidth.value, 0.001f)
        assertEquals(tablet.prim("formContentMaxWidth").content.toFloat(), FolioLayout.Tablet.FormContentMaxWidth.value, 0.001f)
        assertEquals(tablet.prim("dialogMaxWidth").content.toFloat(), FolioLayout.Tablet.DialogMaxWidth.value, 0.001f)
        assertEquals(tablet.prim("readerSpreadPageHeight").content.toFloat(), FolioLayout.Tablet.ReaderSpreadPageHeight.value, 0.001f)

        val grid = layout.obj("grid")
        assertEquals(grid.prim("adaptiveMinCellWidth").content.toFloat(), FolioLayout.Grid.AdaptiveMinCellWidth.value, 0.001f)
        val (phoneGapX, phoneGapY) = grid.prim("gapPhone").content.split("x").map { it.toFloat() }
        assertEquals(phoneGapX, FolioLayout.Grid.GapPhoneHorizontal.value, 0.001f)
        assertEquals(phoneGapY, FolioLayout.Grid.GapPhoneVertical.value, 0.001f)
        val (tabletGapX, tabletGapY) = grid.prim("gapTablet").content.split("x").map { it.toFloat() }
        assertEquals(tabletGapX, FolioLayout.Grid.GapTabletHorizontal.value, 0.001f)
        assertEquals(tabletGapY, FolioLayout.Grid.GapTabletVertical.value, 0.001f)

        val breakpoints = layout.obj("breakpoints")
        val compactMaxExclusive = breakpoints.prim("compact").content
            .removePrefix("<").removeSuffix("dp").toFloat()
        assertEquals(compactMaxExclusive - 1f, FolioLayout.Breakpoints.CompactMaxWidth.value, 0.001f)
        val (mediumMin, mediumMax) = breakpoints.prim("medium").content
            .removeSuffix("dp").split("-").map { it.toFloat() }
        assertEquals(mediumMin, FolioLayout.Breakpoints.MediumMinWidth.value, 0.001f)
        assertEquals(mediumMax, FolioLayout.Breakpoints.MediumMaxWidth.value, 0.001f)
        val expandedMin = breakpoints.prim("expanded").content
            .removePrefix(">=").removeSuffix("dp").toFloat()
        assertEquals(expandedMin, FolioLayout.Breakpoints.ExpandedMinWidth.value, 0.001f)
        assertEquals(compactMaxExclusive, FolioLayout.Breakpoints.MediumMinWidth.value, 0.001f)
        assertEquals(mediumMax + 1f, FolioLayout.Breakpoints.ExpandedMinWidth.value, 0.001f)
    }

    @Test
    fun motionMatchesTokensJson() {
        val motion = tokens.obj("motion")
        assertEquals(motion.prim("fast").content.toInt(), FolioMotion.FastMs)
        assertEquals(motion.prim("normal").content.toInt(), FolioMotion.NormalMs)
        assertEquals(motion.prim("slow").content.toInt(), FolioMotion.SlowMs)
        assertEquals("FastOutSlowIn", motion.prim("easing").content)
    }

    private fun FolioColors.colorSlots(): Map<String, Color> = mapOf(
        "background" to background,
        "surface" to surface,
        "card" to card,
        "card2" to card2,
        "card3" to card3,
        "border" to border,
        "borderStrong" to borderStrong,
        "text" to text,
        "textSecondary" to textSecondary,
        "textTertiary" to textTertiary,
        "primary" to primary,
        "primaryDeep" to primaryDeep,
        "onPrimary" to onPrimary,
        "primarySoft" to primarySoft,
        "star" to star,
        "pine" to pine,
        "pineSoft" to pineSoft,
        "plum" to plum,
        "plumSoft" to plumSoft,
        "slate" to slate,
        "slateSoft" to slateSoft,
        "rose" to rose,
        "roseSoft" to roseSoft,
        "error" to error,
        "track" to track,
        "barFillFrom" to barFillFrom,
        "barFillTo" to barFillTo,
        "scrim" to scrim,
        "glass" to glass,
        "glassBorder" to glassBorder,
    )

    private fun parseColor(raw: String): Color {
        if (raw.startsWith("#")) {
            val hex = raw.removePrefix("#").toLong(16)
            return Color((0xFF000000L or hex).toInt())
        }
        val match = Regex("""rgba?\(\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)(?:\s*,\s*([\d.]+))?\s*\)""").matchEntire(raw)
            ?: error("Unsupported color literal: $raw")
        val r = match.groupValues[1].toInt()
        val g = match.groupValues[2].toInt()
        val b = match.groupValues[3].toInt()
        val alpha = match.groupValues[4].toFloatOrNull() ?: 1f
        return Color(r / 255f, g / 255f, b / 255f, alpha)
    }

    private fun loadTokens(): JsonObject {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            val candidate = File(dir, "design/folio/tokens.json")
            if (candidate.isFile) {
                return Json.parseToJsonElement(candidate.readText(Charsets.UTF_8)).jsonObject
            }
            dir = dir.parentFile
        }
        error("design/folio/tokens.json not found from ${System.getProperty("user.dir")}")
    }
}

private fun JsonObject.obj(key: String): JsonObject = getValue(key).jsonObject
private fun JsonObject.arr(key: String): JsonArray = getValue(key).jsonArray
private fun JsonObject.prim(key: String): JsonPrimitive = getValue(key).jsonPrimitive
