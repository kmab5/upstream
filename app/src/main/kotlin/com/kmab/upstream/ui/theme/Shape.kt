package com.kmab.upstream.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

object UpstreamSpace {
    val gutter = 16.dp
    val sectionGap = 24.dp
    val sheetPad = 24.dp
    val rowMin = 56.dp
    val timeCol = 60.dp
}

object UpstreamShape {
    val chip = RoundedCornerShape(8.dp)
    val field = RoundedCornerShape(12.dp)
    val button = RoundedCornerShape(12.dp)
    val card = RoundedCornerShape(14.dp)
    val fab = RoundedCornerShape(14.dp)
    val sheet = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)

    val m3 = Shapes(
        small = chip,
        medium = field,
        large = card,
    )
}
