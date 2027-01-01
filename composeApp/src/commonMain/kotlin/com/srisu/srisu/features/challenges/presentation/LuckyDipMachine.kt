package com.srisu.srisu.features.challenges.presentation

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.imageResource
import org.jetbrains.compose.resources.painterResource
import srisu.composeapp.generated.resources.*

// Original 390 × 342 demo coordinates, in paint order. Every fourth capsule starts together.
private val centers = listOf(
    Offset(112f, 178f), Offset(154f, 191f), Offset(199f, 196f), Offset(241f, 191f),
    Offset(279f, 168f), Offset(103f, 137f), Offset(143f, 147f), Offset(195f, 150f),
    Offset(235f, 140f), Offset(284f, 127f), Offset(127f, 98f), Offset(169f, 106f),
    Offset(252f, 96f), Offset(212f, 87f),
)

private val easeInOut = CubicBezierEasing(.42f, 0f, .58f, 1f)
private val ease = CubicBezierEasing(.25f, .1f, .25f, 1f)
private const val halfJump = 240
private const val stagger = 35
internal const val DrawDuration = 2 * halfJump + 3 * stagger

internal fun capsuleLift(elapsed: Float, index: Int): Float {
    val phase = ((elapsed - (index % 4) * stagger) / halfJump).coerceIn(0f, 2f)
    return easeInOut.transform(if (phase < 1f) phase else 2f - phase)
}

// The ticket replaces the machine at 585 ms, just before the 670 ms dial turn finishes.
internal fun dialAngle(elapsed: Float) = 360f * easeInOut.transform((elapsed / 670f).coerceIn(0f, 1f))

@Composable internal fun LuckyDipMachine(elapsed: State<Float>, modifier: Modifier) {
    val atlas = imageResource(Res.drawable.challenge_machine_capsules)
    val dial = imageResource(Res.drawable.challenge_machine_dial)
    val globe = remember { Path().apply { addOval(Rect(84f, 25f, 306f, 247f)) } }
    val bob = rememberInfiniteTransition(label = "Lovebirds").animateFloat(
        initialValue = 0f, targetValue = -3f,
        animationSpec = infiniteRepeatable(tween(2100, easing = easeInOut), RepeatMode.Reverse),
        label = "Float",
    )
    Box(modifier.aspectRatio(390f / 342f), contentAlignment = androidx.compose.ui.AbsoluteAlignment.TopLeft) {
        Image(painterResource(Res.drawable.challenge_machine), null, Modifier.matchParentSize())
        Canvas(Modifier.matchParentSize()) {
            val time = elapsed.value
            scale(size.width / 390f, size.height / 342f, Offset.Zero) {
                val cell = atlas.width / 5
                if (cell > 0) clipPath(globe) {
                    centers.forEachIndexed { index, center ->
                        val lift = capsuleLift(time, index)
                        withTransform({
                            translate(center.x, center.y)
                            rotate((index * 53 % 126 - 60).toFloat(), Offset.Zero)
                            translate(0f, -14f * lift)
                            rotate(-18f * lift, Offset(0f, 1.5f))
                        }) {
                            drawImage(atlas, srcOffset = IntOffset(index % 5 * cell, 0),
                                srcSize = IntSize(cell, atlas.height), dstOffset = IntOffset(-28, -28),
                                dstSize = IntSize(56, 56))
                        }
                    }
                }
                rotate(dialAngle(time), Offset(195f, 273f)) {
                    drawImage(dial, dstOffset = IntOffset(159, 255), dstSize = IntSize(72, 36))
                }
            }
        }
        Image(painterResource(Res.drawable.challenge_machine_birds), null,
            Modifier.fillMaxWidth(160f / 390f).aspectRatio(1.6f).graphicsLayer {
                translationX = size.width * 115f / 160f
                translationY = size.height * (80f + bob.value) / 100f
            })
        Image(painterResource(Res.drawable.challenge_machine_glass), null, Modifier.matchParentSize())
    }
}

@Composable internal fun Modifier.drawReveal(activityId: String, duration: Int): Modifier {
    val progress = remember(activityId) { Animatable(0f) }
    LaunchedEffect(progress) { progress.animateTo(1f, tween(duration, easing = ease)) }
    return graphicsLayer {
        alpha = .15f + .85f * progress.value
        translationY = 7.dp.toPx() * (1f - progress.value)
    }
}
