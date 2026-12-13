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
    val card = RoundedCornerShape(18.dp)
    val fab = RoundedCornerShape(18.dp)
    val sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    val m3 = Shapes(
        small = chip,
        medium = card,
        large = RoundedCornerShape(28.dp),
    )
}
