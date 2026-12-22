package com.srisu.srisu.features.couplechat.presentation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.srisu.srisu.theme.AfterglowColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import org.jetbrains.compose.resources.painterResource
import srisu.composeapp.generated.resources.*
import kotlin.coroutines.coroutineContext
import kotlin.math.*
import kotlin.random.Random
import kotlin.time.TimeSource

internal val GlowKind.art get() = when (this) {
    GlowKind.LOVE, GlowKind.MISS, GlowKind.HUG -> Res.drawable.glow_love
    GlowKind.NIGHT -> Res.drawable.glow_night
    GlowKind.KISS -> Res.drawable.glow_kiss
    GlowKind.PROUD -> Res.drawable.glow_proud
    GlowKind.SONG -> Res.drawable.glow_song
    GlowKind.YEAR -> Res.drawable.glow_year
}

@Composable
internal fun RomanticMessageOverlay(
    events: Flow<RomanticEffect>, accountId: Long?, roomId: String?, enabled: Boolean,
    modifier: Modifier = Modifier, mode: GlowMode = GlowMode.Auto,
) {
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    if (!enabled || mode == GlowMode.Off || !lifecycle.isAtLeast(Lifecycle.State.RESUMED)) return
    var active by remember(accountId, roomId) { mutableStateOf<RomanticEffect?>(null) }
    val progress = remember { Animatable(0f) }
    var still by remember { mutableStateOf(false) }
    LaunchedEffect(events, accountId, roomId, mode) {
        var last: kotlin.time.TimeMark? = null
        still = mode == GlowMode.Gentle || coroutineContext[MotionDurationScale]?.scaleFactor == 0f
        events.filter {
            it.accountId == accountId && it.roomId == roomId &&
                (it.manual || (last?.elapsedNow()?.inWholeMilliseconds ?: Long.MAX_VALUE) >= 3300)
        }.collectLatest { effect ->
            last = TimeSource.Monotonic.markNow()
            progress.snapTo(0f)
            active = effect
            try {
                if (still) delay(1200)
                else progress.animateTo(1f, tween(effect.kind.duration, easing = LinearEasing))
            } finally {
                active = null
            }
        }
    }
    active?.let { GlowScene(it.kind, it.seed, still, modifier) { progress.value } }
}

private val GlowKind.duration get() = when (this) {
    GlowKind.YEAR -> 4900
    GlowKind.MISS, GlowKind.HUG -> 2700
    GlowKind.PROUD -> 2200
    else -> 4000
}

private class Ray(val index: Int, kind: GlowKind, random: Random) {
    val x = random.nextFloat() * .96f + .02f
    val y = .14f + random.nextFloat() * .62f
    val sway = random.nextFloat() - .5f
    val delay = when (kind) {
        GlowKind.LOVE -> .035f * index
        GlowKind.MISS -> .055f * index
        GlowKind.NIGHT -> random.nextFloat() * 1.35f
        GlowKind.PROUD -> (if (index % 2 == 0) .59f else .01f) + random.nextFloat() * .18f
        else -> random.nextFloat() * .85f
    }
    val seconds = when (kind) {
        GlowKind.PROUD -> 1.35f
        GlowKind.MISS -> 1.85f
        GlowKind.NIGHT -> .95f + random.nextFloat() * 1.2f
        GlowKind.YEAR -> 2.75f + random.nextFloat() * 1.05f
        GlowKind.HUG -> 1.8f
        else -> 1.9f + random.nextFloat() * 1.1f
    }
    val diameter = when (kind) {
        GlowKind.YEAR -> 30f + random.nextFloat() * 29f
        GlowKind.LOVE -> 12f + random.nextFloat() * 30f
        GlowKind.NIGHT, GlowKind.MISS, GlowKind.PROUD -> 8f + random.nextFloat() * 18f
        else -> 12f + random.nextFloat() * 19f
    }
}

@Composable
internal fun GlowScene(kind: GlowKind, seed: Int, still: Boolean, modifier: Modifier, progress: () -> Float) {
    val sprite = painterResource(kind.art)
    val birds = if (kind == GlowKind.MISS || kind == GlowKind.HUG) painterResource(Res.drawable.glow_pair) else null
    val rays = remember(seed, kind) {
        val random = Random(seed)
        List(kind.count) { Ray(it, kind, random) }
    }
    val halo = remember(kind) {
        when (kind) {
            GlowKind.LOVE -> AfterglowColors.heart
            GlowKind.NIGHT, GlowKind.PROUD -> AfterglowColors.gold
            else -> null
        }?.let { Brush.radialGradient(listOf(it, it.copy(alpha = 0f)), center = Offset.Zero, radius = 1f) }
    }
    Canvas(modifier.clipToBounds().clearAndSetSemantics { }) {
        if (still) {
            stamp(sprite, Offset(size.width - 36.dp.toPx(), size.height * .82f), 42.dp.toPx(), 1f, 0f, halo)
            return@Canvas
        }
        val seconds = progress() * kind.duration / 1000f
        val w = size.width
        val h = size.height
        val unit = min(w / 390f, density)
        for (ray in rays) with(ray) {
            val t = (seconds - delay) / this.seconds
            if (t <= 0f || t >= 1f) return@with
            val pulse = sin(PI.toFloat() * t)
            var alpha = min(1f, min(t * 7f, (1f - t) * 6f))
            var scale = .55f + .48f * pulse
            var rotation = 18f * sin(t * 7f - 1f)
            val point = when (kind) {
                GlowKind.MISS -> {
                    val distance = max(0f, 1f - t / .7f)
                    center + Offset((if (index % 2 == 0) -.48f else .48f) * w * distance,
                        sway * h * .56f * distance - max(0f, t - .7f) * 215f * unit)
                }
                GlowKind.NIGHT -> {
                    alpha = pulse
                    scale = pulse * 1.1f
                    rotation = t * 90f
                    Offset(x * w, y * h)
                }
                GlowKind.PROUD -> {
                    val angle = index * 2.4f
                    val origin = if (index % 2 == 0) Offset(.69f * w, .60f * h) else Offset(.26f * w, .38f * h)
                    alpha *= 1f - t
                    origin + Offset(cos(angle), sin(angle)) * ((55f + index % 8 * 15f) * unit * t)
                }
                GlowKind.KISS -> {
                    rotation = t * 340f
                    Offset(x * w + sway * 109f * unit * t, h * (1.12f * t - .06f))
                }
                else -> Offset(x * w + sway * 109f * unit * sin(t * 8f), h * (1.05f - t * if (kind == GlowKind.SONG) .97f else 1.18f))
            }
            stamp(sprite, point, diameter * unit * scale, alpha, rotation, halo)
        }
        if (birds != null) {
            val alpha = min(seconds * 3f, (2.4f - seconds) * 3f).coerceIn(0f, 1f)
            val width = min(w * .35f, 160.dp.toPx()) * (.8f + alpha * .2f)
            translate(center.x - width / 2, center.y - width / 3) {
                with(birds) { draw(Size(width, width * .663f), alpha) }
            }
        }
    }
}

private fun DrawScope.stamp(sprite: Painter, point: Offset, d: Float, alpha: Float, angle: Float, halo: Brush?) {
    rotate(angle, point) {
        if (halo != null) translate(point.x, point.y) {
            scale(d, d, pivot = Offset.Zero) {
                drawRect(halo, topLeft = Offset(-1f, -1f), size = Size(2f, 2f), alpha = alpha * .72f)
            }
        }
        translate(point.x - d / 2, point.y - d / 2) { with(sprite) { draw(Size(d, d), alpha) } }
    }
}
