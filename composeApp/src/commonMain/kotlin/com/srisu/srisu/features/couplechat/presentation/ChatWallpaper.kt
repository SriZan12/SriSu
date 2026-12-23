package com.srisu.srisu.features.couplechat.presentation

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.srisu.srisu.theme.*
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import srisu.composeapp.generated.resources.*
import kotlin.math.roundToInt

private data class Illustration(
    val sky: Pair<Color, Color>, val texture: DrawableResource? = null, val landscape: DrawableResource? = null
)

private fun ChatPaper.illustration() = when (this) {
    ChatPaper.PEACH -> Illustration(AfterglowColors.peach, Res.drawable.glow_sky0, Res.drawable.between_normal0)
    ChatPaper.ALPINE -> Illustration(AfterglowColors.alpine, Res.drawable.glow_sky1, Res.drawable.between_normal1)
    ChatPaper.MOON -> Illustration(AfterglowColors.moon, Res.drawable.glow_sky2, Res.drawable.between_normal2)
    ChatPaper.RAIN -> Illustration(AfterglowColors.rain, Res.drawable.glow_sky3, Res.drawable.between_normal3)
    ChatPaper.ROSE -> Illustration(AfterglowColors.rose, Res.drawable.glow_sky4, Res.drawable.between_love0)
    ChatPaper.LANTERNS -> Illustration(AfterglowColors.lanterns, Res.drawable.glow_sky5, Res.drawable.between_year0)
    ChatPaper.PARTY -> Illustration(AfterglowColors.party, Res.drawable.glow_sky6, Res.drawable.between_cake0)
    ChatPaper.NOTES -> Illustration(AfterglowColors.notes, Res.drawable.glow_sky7)
    ChatPaper.PHOTO -> Illustration(AfterglowColors.photo)
    ChatPaper.PURE -> null
}

@Composable
internal fun ChatPaper.skyColor(strength: Float): Color {
    val background = MaterialTheme.colorScheme.background
    val shades = remember(this) { illustration()?.sky }
    val tint = when {
        shades == null -> background
        background.luminance() < .5f -> shades.second
        else -> shades.first
    }
    return lerp(background, tint, strength)
}

@Composable
internal fun ChatWallpaper(
    paper: ChatPaper, strength: Float, photo: ImageBitmap?, modifier: Modifier, sample: Boolean = false,
) {
    val scene = remember(paper) { paper.illustration() }
    val sky = paper.skyColor(strength)
    Box(modifier.background(sky)) {
        if (paper == ChatPaper.PHOTO) {
            if (photo == null) Icon(Icons.Outlined.AddPhotoAlternate, null, Modifier.align(Alignment.Center))
            else Image(photo, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop,
                alpha = if (sample) 1f else strength * .62f)
        }
        scene?.texture?.let {
            Image(painterResource(it), null, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds, alpha = strength)
        }
        scene?.landscape?.let {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(if (sample) .54f else .37f)) {
                Image(painterResource(it), null, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds,
                    alpha = if (sample) 1f else strength * .83f)
                Spacer(Modifier.matchParentSize().background(Brush.verticalGradient(0f to sky, .35f to sky.copy(alpha = 0f))))
            }
        }
    }
}

@Composable
internal fun WallpaperPicker(prefs: GlowPrefs, photo: ImageBitmap?, change: (GlowPrefs) -> Unit,
    pick: () -> Unit, forget: () -> Unit, close: () -> Unit) {
    val colors = MaterialTheme.chatColors
    var strength by remember(prefs.strength) { mutableFloatStateOf(prefs.strength) }
    Text("Only on your screen. Your bubble colours stay the same.", style = MaterialTheme.typography.bodySmall, color = colors.metadata)
    val columns = if (LocalDensity.current.fontScale > 1.35f) 2 else 3
    ChatPaper.entries.chunked(columns).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (paper in row) {
                val current = prefs.paper == paper
                Column(Modifier.weight(1f).selectable(current, role = Role.RadioButton) {
                    if (paper == ChatPaper.PHOTO && photo == null) pick()
                    else {
                        change(prefs.copy(paper = paper, strength = strength))
                        close()
                    }
                }, horizontalAlignment = Alignment.CenterHorizontally) {
                    val shape = MaterialTheme.shapes.large
                    Box(Modifier.fillMaxWidth().aspectRatio(.81f).clip(shape)
                        .then(if (current) Modifier.border(2.dp, colors.text, shape) else Modifier.border(1.dp, colors.text.copy(alpha = .1f), shape))) {
                        ChatWallpaper(paper, if (current) strength else 1f, photo, Modifier.matchParentSize(), sample = true)
                        if (paper != ChatPaper.PHOTO || photo != null) {
                            Column(Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
                                Spacer(Modifier.fillMaxHeight(.27f))
                                Spacer(Modifier.fillMaxWidth(.54f).height(11.dp).background(if (paper == ChatPaper.PURE) colors.incoming else colors.scheme.surface, CircleShape))
                                Spacer(Modifier.height(6.dp))
                                Spacer(Modifier.align(Alignment.End).fillMaxWidth(.42f).height(11.dp).background(colors.outgoing, CircleShape))
                            }
                        }
                        if (current) Icon(Icons.Outlined.Check, null, Modifier.align(Alignment.TopEnd).padding(6.dp)
                            .background(colors.text, CircleShape).padding(3.dp).size(15.dp), tint = colors.scheme.surface)
                    }
                    Text(if (paper == ChatPaper.PHOTO && photo != null) "My photo" else paper.title,
                        Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                }
            }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    Row(Modifier.padding(top = 18.dp)) {
        Text("Wallpaper strength", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        Text("${(strength * 100).roundToInt()}%", style = MaterialTheme.typography.bodySmall)
    }
    Slider(strength, { strength = (it * 100).roundToInt() / 100f }, valueRange = .15f..1f,
        onValueChangeFinished = { change(prefs.copy(strength = strength)) },
        modifier = Modifier.semantics { contentDescription = "Wallpaper strength" })
    TextButton(onClick = pick, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Outlined.AddPhotoAlternate, null)
        Spacer(Modifier.width(8.dp))
        Text("Choose your own photo")
    }
    Text("Personal photos stay on this device until you leave the conversation.",
        style = MaterialTheme.typography.bodySmall, color = colors.metadata)
    if (photo != null) TextButton(onClick = forget) { Text("Forget photo") }
}
