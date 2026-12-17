package com.srisu.srisu.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.MaterialTheme

/** Discover 311:8956, Faves 311:9758. Dark mode uses the shared neutral roles. */
object ExploreTokens {
    val printShape = RoundedCornerShape(6.dp)
    val stampShape = RoundedCornerShape(5.dp)
    val sectionStyle @Composable get() = MaterialTheme.typography.labelSmall.copy(letterSpacing=1.4.sp,fontWeight=FontWeight.Bold)
    val topicStyle @Composable get() = MaterialTheme.typography.labelMedium.copy(fontSize=14.sp,lineHeight=18.sp)
    val tabStyle @Composable get() = MaterialTheme.typography.bodySmall.copy(fontSize=13.sp,fontWeight=FontWeight.Bold)
    val printLabel @Composable get() = MaterialTheme.typography.bodySmall.copy(fontSize=10.sp,lineHeight=12.sp)
    val story @Composable get() = editorial().copy(fontSize=21.sp,lineHeight=26.sp)
    val caption @Composable get() = editorial().copy(fontSize=25.sp,lineHeight=28.sp)
    val heading @Composable get() = editorial().copy(fontSize=32.sp,lineHeight=36.sp)
    val navigationLabel @Composable get() = HomeSpace.type(MaterialTheme.typography).bodySmall.copy(fontSize=11.sp,lineHeight=12.sp)
    val maxWidth = 600.dp
    val avatar = 46.dp
    val pairWidth = 76.dp
    val thumbnailWidth = 112.dp
    val thumbnailHeight = 120.dp
    val filmWidth = 36.dp
    val filmHeight = 46.dp
    fun canvas(colors: ColorScheme) = if (colors.background == LightBackground) Color(0xFFF9F4F2) else colors.background
    fun paper(colors: ColorScheme) = if (colors.background == LightBackground) colors.surface else colors.surfaceContainer
    fun saved(colors: ColorScheme) = if (colors.background == LightBackground) LightSecondaryContainer else colors.surfaceContainerHigh
    @Composable fun editorial(): TextStyle = sriSuTypography(useSerifHeadings = true).headlineMedium
}
