package com.srisu.srisu.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Local to Home. The order of the sky tints matches the seven original landscapes. */
internal object BetweenUs {
    val flagShape = RoundedCornerShape(15.dp)
    val tileShape = RoundedCornerShape(19.dp)
    val photoShape = RoundedCornerShape(6.dp)
    val pointer = RoundedCornerShape(2.dp)
    val dark @Composable get() = HomeSpace.palette === DarkHomeSpace
    // Keep the sky behind system icons in the app's appearance, even for moonlit art.
    private val day = listOf(0xFFFFF0DE,0xFFE0F4F8,0xFFD5D8F6,0xFFDFEDEF,0xFFFFE5EC,0xFFE8DAF2,0xFFE1F2FF)
    private val night = listOf(0xFF2F2432,0xFF19383D,0xFF151A33,0xFF253237,0xFF402537,0xFF201B33,0xFF243147)
    fun sky(index: Int, dark: Boolean) = Color((if (dark) night else day)[index])
    val accent = Color(0xFFFF782D)
    val title @Composable get() = MaterialTheme.typography.headlineMedium.copy(fontSize = 22.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold)
    val section @Composable get() = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold)
    val count @Composable get() = title.copy(fontSize = 25.sp, lineHeight = 31.sp)
    val label @Composable get() = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
    val caption @Composable get() = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp)
    val ticket @Composable get() = if (dark) Color(0xFF1E3733) else Color(0xFFE3F3EC)
    val teal @Composable get() = if (dark) Color(0xFF93E3CA) else Color(0xFF006354)
    private val notes = listOf(0xFFF0E9F8,0xFFFFF1E0,0xFFFFEDF0)
    private val nightNotes = listOf(0xFF302B39,0xFF382F28,0xFF39282C)
    private val backing = listOf(0xFFDDD1EC, 0xFFF3D6B5, 0xFFF7CFD7)
    private val nightBacking = listOf(0xFF494153, 0xFF564439, 0xFF583843)
    @Composable fun backing(i: Int) = Color((if (dark) nightBacking else backing)[i])
    private val tiles = listOf(0xFFFFE9ED,0xFFF0E9FC,0xFFE5F2FF)
    private val nightTiles = listOf(0xFF3B262E,0xFF322A40,0xFF223242)
    private val inks = listOf(0xFFA8294B,0xFF664399,0xFF1C609C)
    private val nightInks = listOf(0xFFFFA9BB,0xFFCCADFF,0xFF94CAFF)
    @Composable fun note(i: Int) = Color((if (dark) nightNotes else notes)[i])
    @Composable fun tile(i: Int) = Color((if (dark) nightTiles else tiles)[i])
    @Composable fun ink(i: Int) = Color((if (dark) nightInks else inks)[i])
}
