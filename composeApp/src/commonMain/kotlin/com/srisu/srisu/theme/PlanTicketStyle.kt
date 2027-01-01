package com.srisu.srisu.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

internal object PlanTicketStyle {
    val ticket = RoundedCornerShape(22.dp)
    val tile = RoundedCornerShape(15.dp)
    val tag = Color(0xFFFFF7EE)
    val ink = Color(0xFF28252A)
    val ready = Color(0xFF226956)
    private val light = listOf(0xFFFFF1DF,0xFFEEEAFC,0xFFFAEEE6,0xFFE2F4E9,0xFFFFEBE6,0xFFE5F2FC).map { Color(it) }
    private val dark = listOf(0xFF392C2A,0xFF312D44,0xFF382928,0xFF203C34,0xFF402929,0xFF253549).map { Color(it) }
    fun paper(colors: ColorScheme, index: Int) = (if (colors.surface.luminance() < .5) dark else light)[index]
    fun accent(colors: ColorScheme) = if (colors.surface.luminance() < .5) Color(0xFFFFAB88) else Color(0xFFB9380D)
}
