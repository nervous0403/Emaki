package com.emaki.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

object FolioShapes {
    val CornerXs = 4.dp
    val CornerSm = 6.dp
    val CornerCoverSm = 10.dp
    val CornerMd = 12.dp
    val CornerCard = 14.dp
    val CornerDialog = 20.dp
    val CornerSheet = 24.dp
    val CornerPill = 999.dp

    val Xs: Shape = RoundedCornerShape(CornerXs)
    val Sm: Shape = RoundedCornerShape(CornerSm)
    val CoverSm: Shape = RoundedCornerShape(CornerCoverSm)
    val Md: Shape = RoundedCornerShape(CornerMd)
    val Card: Shape = RoundedCornerShape(CornerCard)
    val Dialog: Shape = RoundedCornerShape(CornerDialog)
    val Sheet: Shape = RoundedCornerShape(CornerSheet)
    val SheetTop: Shape = RoundedCornerShape(topStart = CornerSheet, topEnd = CornerSheet)
    val Pill: Shape = RoundedCornerShape(CornerPill)

    /** Token name → dp value, used by parity tests against `tokens.json`. */
    val corners: Map<String, Float> = mapOf(
        "xs" to CornerXs.value,
        "sm" to CornerSm.value,
        "coverSm" to CornerCoverSm.value,
        "md" to CornerMd.value,
        "card" to CornerCard.value,
        "dialog" to CornerDialog.value,
        "sheet" to CornerSheet.value,
        "pill" to CornerPill.value,
    )
}
