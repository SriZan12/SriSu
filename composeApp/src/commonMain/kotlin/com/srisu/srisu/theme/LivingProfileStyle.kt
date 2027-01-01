package com.srisu.srisu.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Colours and type scale sampled from the approved Me, You & Us study. */
internal class LivingProfileStyle(val dark: Boolean) {
    val sky = if (dark) Color(0xFF30304B) else Color(0xFFFFE2BF)
    val paper = if (dark) Color(0xFF191716) else Color(0xFFFFFEFB)
    val ink = if (dark) Color(0xFFFFF9F3) else Color(0xFF292524)
    val muted = if (dark) Color(0xFFD3C5BC) else Color(0xFF71635D)
    val line = muted.copy(alpha = .19f)
    val wash = if (dark) Color(0xFF372D27) else Color(0xFFFFF2DB)
    val mint = if (dark) Color(0xFF1E3731) else Color(0xFFE2F2E8)
    val green = if (dark) Color(0xFF9EDAC9) else Color(0xFF236555)
    val coral = if (dark) Color(0xFFFFAC87) else Color(0xFFB73515)
    val ribbon = if (dark) Color(0xFFA45B41) else Color(0xFFDA7350)
    val tape = Color(0xFFEDBB75).copy(alpha = .73f)
    val white = Color.White
    val scrim = Color.Black.copy(alpha = .56f)
    val card = RoundedCornerShape(17.dp)
    val print = RoundedCornerShape(5.dp)
    val page = RoundedCornerShape(5.dp,19.dp,19.dp,5.dp)
    val name @Composable get() = MaterialTheme.typography.titleLarge.copy(fontSize=25.sp,lineHeight=30.sp,fontWeight=FontWeight.Bold,letterSpacing=(-.75).sp)
    val title @Composable get() = name.copy(fontSize=19.sp,lineHeight=24.sp,letterSpacing=(-.5).sp)
    val body @Composable get() = MaterialTheme.typography.bodyMedium.copy(fontSize=15.sp,lineHeight=20.sp)
    val label @Composable get() = body.copy(fontWeight=FontWeight.SemiBold)
    val small @Composable get() = body.copy(fontSize=13.sp,lineHeight=18.sp)
    val mini @Composable get() = small.copy(fontWeight=FontWeight.SemiBold)
    val kicker @Composable get() = mini.copy(fontSize=11.sp,lineHeight=15.sp,letterSpacing=1.sp)
}

@Composable internal fun livingStyle() = LivingProfileStyle(MaterialTheme.colorScheme.background.luminance() < .45f)
