package com.srisu.srisu.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/** Fixed ink on the illustrated sky and fixed white on the Afterlight scrim. */
internal object MomentPalette {
    val skyInk = Color(0xFF233244)
    val paper = Color(0xFFFFFCF6)
    val paperDark = Color(0xFF242225)
    val ink = Color(0xFF292826)
    val night = Color(0xFF101415)
    val white = Color.White
    val heart = Color(0xFFFF908B)
    val card = RoundedCornerShape(5.dp)
    val dock = RoundedCornerShape(topStart = 25.dp, topEnd = 25.dp)
    val tile = RoundedCornerShape(10.dp)
}
