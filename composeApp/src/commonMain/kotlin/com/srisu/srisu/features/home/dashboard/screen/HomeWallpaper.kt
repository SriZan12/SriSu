package com.srisu.srisu.features.home.dashboard.screen

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.srisu.srisu.features.home.dashboard.components.*
import com.srisu.srisu.features.home.dashboard.state.*
import com.srisu.srisu.theme.BetweenUs as B
import com.srisu.srisu.theme.HomeSpace as H
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import srisu.composeapp.generated.resources.*

internal data class Landscape(val image: DrawableResource, val tint: Int, val name: String)

internal enum class Occasion(val deck: List<Landscape>, val decoration: DrawableResource? = null) {
    Everyday(listOf(
        Landscape(Res.drawable.between_normal0, 0, "Peach lake"),
        Landscape(Res.drawable.between_normal1, 1, "Alpine morning"),
        Landscape(Res.drawable.between_normal2, 2, "Moon garden"),
        Landscape(Res.drawable.between_normal3, 3, "Monsoon"),
    )),
    Valentine(listOf(
        Landscape(Res.drawable.between_love0, 4, "Rose valley"),
        Landscape(Res.drawable.between_love1, 0, "Peach lake"),
        Landscape(Res.drawable.between_love2, 2, "Moon garden"),
    ), Res.drawable.between_love),
    Anniversary(listOf(
        Landscape(Res.drawable.between_year0, 5, "Lantern night"),
        Landscape(Res.drawable.between_year1, 0, "Peach lake"),
        Landscape(Res.drawable.between_year2, 2, "Moon garden"),
    ), Res.drawable.between_year),
    Birthday(listOf(
        Landscape(Res.drawable.between_cake0, 6, "Party skies"),
        Landscape(Res.drawable.between_cake1, 1, "Alpine morning"),
        Landscape(Res.drawable.between_cake2, 0, "Peach lake"),
    ), Res.drawable.between_cake),
    Mine(Birthday.deck, Res.drawable.between_own),
    Both(Birthday.deck, Res.drawable.between_cake);

    fun label(c: HomeCoupleUi) = when (this) {
        Mine -> "Your birthday"
        Both -> "Both your birthdays"
        Birthday -> "${c.partner.name}’s birthday"
        Anniversary -> if (c.daysTogether in listOf(366, 367)) "Our first anniversary" else "Our anniversary"
        Valentine -> "Valentine’s Day"
        Everyday -> c.daysTogether?.let { "Day $it together" } ?: "Add date"
    }
}

internal fun occasionFor(events: List<String>): Occasion = when {
    "partner_birthday" in events && "mine_birthday" in events -> Occasion.Both
    "partner_birthday" in events -> Occasion.Birthday
    "mine_birthday" in events -> Occasion.Mine
    "anniversary" in events -> Occasion.Anniversary
    "valentine" in events -> Occasion.Valentine
    else -> Occasion.Everyday
}

internal fun Modifier.homeSwipe(key: Any, drag: (Boolean) -> Unit = {}, step: (Int) -> Unit) = pointerInput(key) {
    var distance = 0f
    detectHorizontalDragGestures(
        onDragStart = { distance = 0f; drag(true) },
        onDragCancel = { drag(false) },
        onDragEnd = {
            drag(false)
            if (kotlin.math.abs(distance) > 32.dp.toPx()) step(if (distance < 0) 1 else -1)
        },
        onHorizontalDrag = { change, delta -> change.consume(); distance += delta }
    )
}

@Stable
internal class WallpaperState(val occasion: Occasion, val index: MutableIntState, val paused: MutableState<Boolean>) {
    val current get() = occasion.deck[index.intValue.mod(occasion.deck.size)]
    fun advance(by: Int, manual: Boolean = true) {
        if (manual) paused.value = true
        index.intValue = (index.intValue + by).mod(occasion.deck.size)
    }
}

@Composable
internal fun rememberWallpaper(c: HomeCoupleUi?): WallpaperState {
    val occasion = occasionFor(c?.statuses?.occasions.orEmpty())
    val index = key(c?.id, occasion.name) { rememberSaveable { mutableIntStateOf(0) } }
    val paused = key(c?.id) { rememberSaveable { mutableStateOf(false) } }
    return remember(occasion, index, paused) { WallpaperState(occasion, index, paused) }
}

@Composable
internal fun HomeWallpaper(
    wall: WallpaperState, list: LazyListState, c: HomeCoupleUi, load: HomeImageLoader,
    actions: HomeActions, canAct: Boolean, modal: Boolean, edit: () -> Unit
) {
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val motion = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
    var dragging by remember { mutableStateOf(false) }
    val visible by remember(list) { derivedStateOf {
        !list.isScrollInProgress && list.layoutInfo.visibleItemsInfo.any { it.key == "couple" && it.offset + it.size > it.size / 4 }
    } }
    val playing = !wall.paused.value && motion > 0
    if (playing && visible && !dragging && !modal && lifecycle == Lifecycle.State.RESUMED) {
        LaunchedEffect(wall, wall.current) {
            delay(8_000)
            wall.advance(1, manual = false)
        }
    }
    val own = c.moments.firstOrNull { it.own }?.person
    fun status(id: Long?) = c.statuses?.items?.find { it.author == id }?.text.orEmpty()
    val mine = status(c.account)
    val other = status(c.partner.id)
    val cast = when {
        mine == "Miss you" && other == mine -> Res.drawable.between_close
        mine == "Happy" -> Res.drawable.between_happy
        mine == "Busy" || mine == "A little busy" -> Res.drawable.between_busy
        else -> Res.drawable.between_pair
    }
    val chat: () -> Unit = {
        when {
            wall.occasion == Occasion.Birthday || wall.occasion == Occasion.Both -> actions.onDraft("birthday")
            wall.occasion == Occasion.Anniversary -> actions.onDraft("anniversary")
            wall.occasion == Occasion.Valentine -> actions.onDraft("valentine")
            other == "Miss you" -> actions.onDraft("missToo")
            else -> actions.onChat()
        }
    }
    val dark = B.dark
    val paper = H.paper
    val big = LocalDensity.current.fontScale > 1.3f
    Column {
        BoxWithConstraints(Modifier.fillMaxWidth().testTag("home-wallpaper").homeSwipe(wall, { dragging = it }) { wall.advance(it) }) {
            val artHeight = (maxWidth * (180f/390f)).coerceIn(168.dp, 240.dp)
            Crossfade(wall.current, Modifier.matchParentSize(), tween(460), label = "Wallpaper") { scene ->
                val sky = B.sky(scene.tint, dark)
                val nightScene = scene.tint == 2 || scene.tint == 5
                val skyFade = if (dark == nightScene) .09f else .46f
                Box(Modifier.fillMaxSize()) {
                    Image(painterResource(scene.image), scene.name, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                        0f to sky, skyFade to sky.copy(alpha = 0f),
                        .84f to paper.copy(alpha = 0f), 1f to paper
                    )))
                }
            }
            Column {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(top = 5.dp)) {
                    val empty = when (c.statusState) {
                        HomeStatus.FAILED -> "Unavailable"
                        HomeStatus.LOADING -> "…"
                        else -> ""
                    }
                    Bubble(own, load, mine.ifBlank { empty.ifEmpty { "Set status" } }, true,
                        Modifier.weight(1f), canAct && c.statusesFresh, edit)
                    Bubble(c.partner, load, other.ifBlank { empty.ifEmpty { "Say hello" } }, false,
                        Modifier.weight(1f), true, chat)
                }
                Spacer(Modifier.height(if (big) 122.dp else artHeight - 53.dp))
            }
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(artHeight).clearAndSetSemantics {}) {
                @Composable fun layer(res: DrawableResource) {
                    Image(painterResource(res), null, Modifier.fillMaxSize(),
                        alignment = Alignment.BottomCenter, contentScale = ContentScale.Fit)
                }
                layer(cast)
                wall.occasion.decoration?.let { layer(it) }
                if (wall.occasion == Occasion.Both) layer(Res.drawable.between_own)
                Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth(.52f).height(artHeight * .49f)) {
                    Box(Modifier.weight(1f).fillMaxHeight().clickable(enabled = canAct && c.statusesFresh, onClick = edit))
                    Box(Modifier.weight(1f).fillMaxHeight().clickable(onClick = chat))
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(36.dp).padding(horizontal = 12.dp)) {
            Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ wall.advance(-1) }) { Icon(Icons.Outlined.ChevronLeft, "Previous wallpaper", Modifier.size(16.dp), H.muted) }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    wall.occasion.deck.indices.forEach {
                        val active = wall.index.intValue == it
                        Box(Modifier.size(if (active) 17.dp else 6.dp, 6.dp).background(if (active) H.ink else H.line, H.pill))
                    }
                }
                IconButton({ wall.advance(1) }) { Icon(Icons.Outlined.ChevronRight, "Next wallpaper", Modifier.size(16.dp), H.muted) }
            }
            if (motion > 0f) IconButton({ wall.paused.value = playing }, Modifier.align(Alignment.CenterEnd)) {
                Box(Modifier.size(26.dp).background(H.warm, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        if (playing) "Pause wallpapers" else "Play wallpapers", Modifier.size(15.dp), H.muted)
                }
            }
        }
    }
}

@Composable
private fun Bubble(person: HomePersonUi?, load: HomeImageLoader, text: String, own: Boolean,
                   modifier: Modifier, enabled: Boolean, click: () -> Unit) {
    Box(modifier.heightIn(min = 48.dp).clickable(enabled = enabled, role = Role.Button,
        onClickLabel = if (own) "Set your private status" else "Chat with your partner", onClick = click),
        contentAlignment = Alignment.Center) {
        Box(Modifier.padding(horizontal = 3.dp)) {
            val large = LocalDensity.current.fontScale > 1.3f
            val shape = if (large) B.flagShape else H.pill
            Row(Modifier.shadow(7.dp, shape).background(H.paper, shape)
                .padding(start = if (large) 11.dp else 6.dp, end = 11.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (person != null && LocalDensity.current.fontScale < 1.65f) PersonAvatar(person, load, 26.dp)
                Text(text, style = B.label, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
            Box(Modifier.align(Alignment.BottomCenter).offset(x = if (own) 20.dp else (-20).dp, y = 4.dp)
                .size(11.dp).rotate(45f).background(H.paper, B.pointer))
        }
    }
}

@Composable
internal fun SoloLandscape() {
    Box(Modifier.fillMaxWidth().aspectRatio(390f/180f)) {
        Image(painterResource(Res.drawable.between_normal0), null, Modifier.fillMaxSize())
        val sky = B.sky(0, B.dark)
        val paper = H.paper
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to sky, .46f to sky.copy(alpha = 0f), .84f to paper.copy(alpha = 0f), 1f to paper
        )))
        Image(painterResource(Res.drawable.between_solo), null, Modifier.fillMaxSize())
    }
}
