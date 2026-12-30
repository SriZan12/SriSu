package com.srisu.srisu.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

// Derived from the approved challenge illustrations. Ink is fixed on the sketch paper.
internal object ChallengePalette {
    fun rust(colors: ColorScheme) = if (colors.background.luminance() < .5f) Color(0xFFFFAD90) else Color(0xFFA34028)
    fun leaf(colors: ColorScheme) = if (colors.background.luminance() < .5f) Color(0xFF89D6B4) else Color(0xFF266557)
    val ink = listOf(Color(0xFF283047), Color(0xFFCF4337), Color(0xFF268576), Color(0xFF9459B6))
    val paper = Color(0xFFFFF6E5)
    val ruled = Color(0xFFF2E6D2)
    val peach = Color(0xFFFFB491)
    val mint = Color(0xFFBFE6C9)
    val yellow = Color(0xFFFFF3BF)
}

internal enum class ChallengeWash(val light: Color, val dark: Color) {
    Rose(Color(0xFFFFE0CE), Color(0xFF49292B)),
    Mint(Color(0xFFD0EBDF), Color(0xFF1E3938)),
    Sky(Color(0xFFC3E2EE), Color(0xFF17304D)),
    Paper(Color(0xFFFFEBCF), Color(0xFF422D34));

    fun tint(colors: ColorScheme) = if (colors.background.luminance() < .5f) dark else light
}
