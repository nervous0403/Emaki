package com.emaki.core.designsystem.theme

import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object FolioSpacing {
    val Xs = 4.dp
    val Sm = 8.dp
    val Md = 12.dp
    val Lg = 16.dp
    val Xl = 20.dp
    val Xxl = 24.dp
    val Xxxl = 32.dp

    val all: List<Float> = listOf(Xs.value, Sm.value, Md.value, Lg.value, Xl.value, Xxl.value, Xxxl.value)
}

object FolioLayout {
    object Phone {
        val PageMargin = 20.dp
        const val GridColumns = 2
        val BottomNavHeight = 62.dp
        val FabSize = 52.dp
    }

    object Tablet {
        val PageMargin = 28.dp
        val RailWidth = 88.dp
        val ListPaneWidth = 404.dp
        val SettingsListWidth = 336.dp
        val ContentMaxWidth = 840.dp
        val FormContentMaxWidth = 620.dp
        val DialogMaxWidth = 480.dp
        val ReaderSpreadPageHeight = 560.dp
    }

    object Grid {
        val AdaptiveMinCellWidth = 176.dp
        val GapPhoneHorizontal = 18.dp
        val GapPhoneVertical = 14.dp
        val GapTabletHorizontal = 20.dp
        val GapTabletVertical = 16.dp
    }

    /** Matches Material 3 WindowSizeClass: Compact <600dp, Medium 600–839dp, Expanded >=840dp. */
    object Breakpoints {
        val CompactMaxWidth = 599.dp
        val MediumMinWidth = 600.dp
        val MediumMaxWidth = 839.dp
        val ExpandedMinWidth = 840.dp
    }
}

object FolioTouchTarget {
    val IconButton = 40.dp
    val Button = 42.dp
    val Min = 40.dp
    val Recommended = 48.dp
}

object HairlineBorder {
    val Width: Dp = FolioTokens.BorderWidthDp.dp
}

fun Modifier.hairlineBorder(
    color: Color,
    shape: Shape = RectangleShape,
    width: Dp = HairlineBorder.Width,
): Modifier = border(width = width, color = color, shape = shape)
