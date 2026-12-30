package com.emaki.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

@Immutable
data class FolioColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val card: Color,
    val card2: Color,
    val card3: Color,
    val border: Color,
    val borderStrong: Color,
    val text: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val primary: Color,
    val primaryDeep: Color,
    val onPrimary: Color,
    val primarySoft: Color,
    val star: Color,
    val pine: Color,
    val pineSoft: Color,
    val plum: Color,
    val plumSoft: Color,
    val slate: Color,
    val slateSoft: Color,
    val rose: Color,
    val roseSoft: Color,
    val error: Color,
    val track: Color,
    val barFillFrom: Color,
    val barFillTo: Color,
    val scrim: Color,
    val glass: Color = Color.Transparent,
    val glassBorder: Color = Color.Transparent,
    val hasElevation: Boolean = false,
)

private fun rgba(r: Int, g: Int, b: Int, alpha: Float): Color = Color(r / 255f, g / 255f, b / 255f, alpha)

/** Single source of truth for Folio palette tokens; mirrored by `design/folio/tokens.json`. */
object FolioTokens {
    val Paper = FolioColors(
        isDark = false,
        background = Color(0xFFF5F1E8.toInt()),
        surface = Color(0xFFFCFAF5.toInt()),
        card = Color(0xFFFFFDF9.toInt()),
        card2 = Color(0xFFEDE7DA.toInt()),
        card3 = Color(0xFFE4DDCD.toInt()),
        border = Color(0xFFE2DACC.toInt()),
        borderStrong = Color(0xFFC9BFAC.toInt()),
        text = Color(0xFF191612.toInt()),
        textSecondary = Color(0xFF5E574B.toInt()),
        textTertiary = Color(0xFF91897A.toInt()),
        primary = Color(0xFFD9481F.toInt()),
        primaryDeep = Color(0xFFB83A16.toInt()),
        onPrimary = Color(0xFFFFF6EF.toInt()),
        primarySoft = Color(0xFFFBE6DD.toInt()),
        star = Color(0xFFC98A1B.toInt()),
        pine = Color(0xFF2E7D5B.toInt()),
        pineSoft = Color(0xFFE1F0E8.toInt()),
        plum = Color(0xFF7A4BB5.toInt()),
        plumSoft = Color(0xFFEEE6F8.toInt()),
        slate = Color(0xFF2E6C99.toInt()),
        slateSoft = Color(0xFFE2EEF7.toInt()),
        rose = Color(0xFFB8435A.toInt()),
        roseSoft = Color(0xFFF9E4E8.toInt()),
        error = Color(0xFFC0362C.toInt()),
        track = Color(0xFFE8E1D3.toInt()),
        barFillFrom = Color(0xFFC9411A.toInt()),
        barFillTo = Color(0xFFF0764A.toInt()),
        scrim = rgba(20, 17, 12, 0.45f),
        hasElevation = true,
    )

    val Ink = FolioColors(
        isDark = true,
        background = Color(0xFF12100E.toInt()),
        surface = Color(0xFF1A1715.toInt()),
        card = Color(0xFF1D1A17.toInt()),
        card2 = Color(0xFF26221E.toInt()),
        card3 = Color(0xFF2E2924.toInt()),
        border = Color(0xFF2C2722.toInt()),
        borderStrong = Color(0xFF413B33.toInt()),
        text = Color(0xFFF3EFE6.toInt()),
        textSecondary = Color(0xFFB3AB9C.toInt()),
        textTertiary = Color(0xFF7E766A.toInt()),
        primary = Color(0xFFFF6B45.toInt()),
        primaryDeep = Color(0xFFFF8A68.toInt()),
        onPrimary = Color(0xFF2B0F06.toInt()),
        primarySoft = rgba(255, 107, 69, 0.14f),
        star = Color(0xFFE5B04C.toInt()),
        pine = Color(0xFF6FC79B.toInt()),
        pineSoft = rgba(111, 199, 155, 0.14f),
        plum = Color(0xFFB79CFF.toInt()),
        plumSoft = rgba(183, 156, 255, 0.14f),
        slate = Color(0xFF8FC2EC.toInt()),
        slateSoft = rgba(143, 194, 236, 0.14f),
        rose = Color(0xFFF08A9C.toInt()),
        roseSoft = rgba(240, 138, 156, 0.14f),
        error = Color(0xFFF06A5E.toInt()),
        track = Color(0xFF2C2722.toInt()),
        barFillFrom = Color(0xFFFF6B45.toInt()),
        barFillTo = Color(0xFFFFA07F.toInt()),
        scrim = rgba(4, 3, 2, 0.64f),
        hasElevation = false,
    )

    val Black = FolioColors(
        isDark = true,
        background = Color(0xFF000000.toInt()),
        surface = Color(0xFF0F0D0C.toInt()),
        card = Color(0xFF14110F.toInt()),
        card2 = Color(0xFF1D1916.toInt()),
        card3 = Color(0xFF25201C.toInt()),
        border = Color(0xFF26221E.toInt()),
        borderStrong = Color(0xFF38322B.toInt()),
        text = Color(0xFFF3EFE6.toInt()),
        textSecondary = Color(0xFFB3AB9C.toInt()),
        textTertiary = Color(0xFF7E766A.toInt()),
        primary = Color(0xFFFF6B45.toInt()),
        primaryDeep = Color(0xFFFF8A68.toInt()),
        onPrimary = Color(0xFF2B0F06.toInt()),
        primarySoft = rgba(255, 107, 69, 0.14f),
        star = Color(0xFFE5B04C.toInt()),
        pine = Color(0xFF6FC79B.toInt()),
        pineSoft = rgba(111, 199, 155, 0.14f),
        plum = Color(0xFFB79CFF.toInt()),
        plumSoft = rgba(183, 156, 255, 0.14f),
        slate = Color(0xFF8FC2EC.toInt()),
        slateSoft = rgba(143, 194, 236, 0.14f),
        rose = Color(0xFFF08A9C.toInt()),
        roseSoft = rgba(240, 138, 156, 0.14f),
        error = Color(0xFFF06A5E.toInt()),
        track = Color(0xFF26221E.toInt()),
        barFillFrom = Color(0xFFFF6B45.toInt()),
        barFillTo = Color(0xFFFFA07F.toInt()),
        scrim = rgba(0, 0, 0, 0.72f),
        hasElevation = false,
    )

    /** Reader-only night palette; unspecified roles inherit from [Ink]. */
    val Night = FolioColors(
        isDark = true,
        background = Color(0xFF0A0908.toInt()),
        surface = Color(0xFF161311.toInt()),
        card = Color(0xFF1A1614.toInt()),
        card2 = Ink.card2,
        card3 = Ink.card3,
        border = Color(0xFF2A2520.toInt()),
        borderStrong = Ink.borderStrong,
        text = Color(0xFFF3EFE6.toInt()),
        textSecondary = Color(0xFFB3AB9C.toInt()),
        textTertiary = Color(0xFF7E766A.toInt()),
        primary = Color(0xFFFF6B45.toInt()),
        primaryDeep = Ink.primaryDeep,
        onPrimary = Color(0xFF2B0F06.toInt()),
        primarySoft = rgba(255, 107, 69, 0.14f),
        star = Ink.star,
        pine = Ink.pine,
        pineSoft = Ink.pineSoft,
        plum = Ink.plum,
        plumSoft = Ink.plumSoft,
        slate = Ink.slate,
        slateSoft = Ink.slateSoft,
        rose = Ink.rose,
        roseSoft = Ink.roseSoft,
        error = Ink.error,
        track = Ink.track,
        barFillFrom = Color(0xFFFF6B45.toInt()),
        barFillTo = Color(0xFFFFA07F.toInt()),
        scrim = Ink.scrim,
        glass = rgba(22, 19, 16, 0.58f),
        glassBorder = rgba(255, 255, 255, 0.10f),
        hasElevation = false,
    )

    const val BorderWidthDp = 1

    val palettes: Map<String, FolioColors> = mapOf(
        "paper" to Paper,
        "ink" to Ink,
        "black" to Black,
        "night" to Night,
    )
}

enum class FolioCategory(
    val tokenKey: String,
    val shortLabel: String,
    val color: Color,
) {
    DOUJINSHI("DOUJINSHI", "DOUJINSHI", Color(0xFFF44336.toInt())),
    MANGA("MANGA", "MANGA", Color(0xFFFF9800.toInt())),
    ARTIST_CG("ARTIST_CG", "ARTIST CG", Color(0xFFFBC02D.toInt())),
    GAME_CG("GAME_CG", "GAME CG", Color(0xFF4CAF50.toInt())),
    WESTERN("WESTERN", "WESTERN", Color(0xFF8BC34A.toInt())),
    NON_H("NON_H", "NON-H", Color(0xFF2196F3.toInt())),
    IMAGE_SET("IMAGE_SET", "IMAGE SET", Color(0xFF3F51B5.toInt())),
    COSPLAY("COSPLAY", "COSPLAY", Color(0xFF9C27B0.toInt())),
    ASIAN_PORN("ASIAN_PORN", "ASIAN", Color(0xFF9575CD.toInt())),
    MISC("MISC", "MISC", Color(0xFFF06292.toInt())),
    LOCAL_IMPORT("LOCAL_IMPORT", "LOCAL", Color(0xFF4CAF50.toInt())),
}

/** Category stamp colors keyed by the token keys in `tokens.json`. */
val FolioCategoryColors: Map<String, Color> = FolioCategory.entries.associate { it.tokenKey to it.color }

/** Semantic dot tones (松绿=已下载 / 梅紫=收藏 / 蓝灰=语言·已读 / 玫红=失败·删除). */
enum class FolioMetaTone {
    Pine,
    Plum,
    Slate,
    Rose,
}

fun FolioColors.metaToneColor(tone: FolioMetaTone): Color = when (tone) {
    FolioMetaTone.Pine -> pine
    FolioMetaTone.Plum -> plum
    FolioMetaTone.Slate -> slate
    FolioMetaTone.Rose -> rose
}
