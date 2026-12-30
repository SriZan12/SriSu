package com.srisu.srisu.features.challenges.presentation

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.srisu.srisu.features.challenges.data.*
import com.srisu.srisu.theme.*
import org.jetbrains.compose.resources.painterResource
import srisu.composeapp.generated.resources.*

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.*
import com.srisu.srisu.core.identity.partnerDisplayName
import kotlinx.coroutines.launch

internal val ChallengeState.partnerLabel: String
    @Composable get() = partner?.let { partnerDisplayName(it.id, it.name, home?.couple) } ?: "your partner"

internal fun ChallengeActivity.meta(): String {
    val where = when (mode) { "together" -> "In person"; "apart" -> "Apart"; else -> "Together or apart" }
    val price = when (cost) { "low" -> "Low cost"; "paid" -> "Some cost"; else -> "Free" }
    return "$minutes min · $where · $price"
}

@Composable internal fun ActionPill(label: String, click: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, symbol: ImageVector? = null, secondary: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Button(onClick = click, modifier = modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (secondary) colors.surfaceContainer else colors.onBackground,
            contentColor = if (secondary) colors.onSurface else colors.background),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
        symbol?.let { Icon(it, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
        Text(label, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable internal fun Heading(eyebrow: String, title: String, description: String = "", green: Boolean = false) {
    val palette = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(eyebrow.uppercase(), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center,
            color = if (green) ChallengePalette.leaf(palette) else ChallengePalette.rust(palette))
        Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() })
        if (description.isNotBlank()) Text(description, style = MaterialTheme.typography.bodyMedium,
            color = palette.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable internal fun IdeaRow(activity: ChallengeActivity, info: String = activity.meta(), click: () -> Unit) {
    val (symbol, tone) = when (activity.id) {
        SONG_SWAP, "play-4-v1" -> Icons.Outlined.MusicNote to ChallengeWash.Rose
        PORTRAITS, "play-3-v1" -> Icons.Outlined.Edit to ChallengeWash.Paper
        "time-3-v1", "new-4-v1" -> Icons.Outlined.LocalCafe to ChallengeWash.Mint
        "time-2-v1", "new-3-v1" -> Icons.Outlined.DirectionsWalk to ChallengeWash.Mint
        "new-1-v1" -> Icons.Outlined.Restaurant to ChallengeWash.Paper
        "time-4-v1" -> Icons.Outlined.PhotoCamera to ChallengeWash.Sky
        else -> Icons.Outlined.FavoriteBorder to ChallengeWash.Rose
    }
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = click).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(symbol, null, Modifier.size(46.dp).background(tone.tint(MaterialTheme.colorScheme), CircleShape).padding(11.dp))
        Column(Modifier.weight(1f)) {
            Text(activity.title, style = MaterialTheme.typography.titleMedium)
            Text(info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Outlined.ChevronRight, null)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun LuckyDip(state: ChallengeState, onFilter: (Boolean, Boolean) -> Unit,
    draw: (ChallengeActivity) -> Unit, browse: () -> Unit) {
    val pool = state.drawPool()
    val latest by rememberUpdatedState(state)
    val elapsed = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var turning by remember { mutableStateOf(false) }
    val enabled = state.canAct && pool.isNotEmpty()
    val turn: () -> Unit = {
        if (enabled && !turning) {
            turning = true
            scope.launch {
                try {
                    elapsed.animateTo(DrawDuration.toFloat(), tween(DrawDuration, easing = LinearEasing))
                    if (latest.canAct) latest.drawPool().randomOrNull()?.let(draw)
                    elapsed.snapTo(0f)
                } finally {
                    turning = false
                }
            }
        }
    }
    Column(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Heading("Lucky dip", "What fits tonight?", green = true)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            @Composable fun chip(text: String, active: Boolean, toggle: () -> Unit) {
                val colors = MaterialTheme.colorScheme
                Surface(onClick = toggle, enabled = !turning, shape = CircleShape,
                    modifier = Modifier.heightIn(min = 44.dp).semantics { selected = active },
                    color = if (active) colors.onBackground else colors.surface,
                    contentColor = if (active) colors.background else colors.onSurface) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (active) Icon(Icons.Outlined.Check, null, Modifier.size(17.dp))
                        Text(text, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            chip("15 min or less", state.quick) { onFilter(state.apart, !state.quick) }
            chip("Works apart", state.apart) { onFilter(!state.apart, state.quick) }
        }
        LuckyDipMachine(elapsed.asState(), Modifier.widthIn(max = 350.dp).fillMaxWidth()
            .semantics { contentDescription = "Turn the dial" }
            .clickable(enabled = enabled && !turning, onClick = turn))
        Text(when (pool.size) {
            0 -> "No matching ideas. Try clearing a filter."
            1 -> "One idea matches your choices"
            else -> "${pool.size} ideas in the mix · Take another if you like"
        }, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        ActionPill("Draw an idea", turn, enabled = enabled, symbol = Icons.Outlined.Casino)
        TextButton(onClick = browse, enabled = !turning) {
            Icon(Icons.Outlined.List, null, Modifier.size(19.dp))
            Text("  Browse all ${state.home?.collections.orEmpty().sumOf { it.activities.size }}")
        }
    }
}

@Composable internal fun Trail(state: ChallengeState, open: (String) -> Unit, select: (ChallengeActivity) -> Unit) {
    val current = state.home?.current
    val past = state.history.items.firstOrNull { it.state == "completed" } ?: state.home?.lastCompleted
    val suggestions = state.home?.collections.orEmpty().flatMap { it.activities }
        .filter { it.id != current?.activity?.id && it.id != past?.activity?.id }
    val next = suggestions.firstOrNull { it.id == "time-3-v1" } ?: suggestions.firstOrNull()
    var focus by rememberSaveable(current?.id, past?.id) {
        mutableIntStateOf(if (current != null) 1 else if (past != null) 0 else 2)
    }
    val choices = listOf(past?.activity, current?.activity, next)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Our trail", style = MaterialTheme.typography.headlineMedium)
        BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(390f / 363f)) {
            Image(painterResource(Res.drawable.challenge_trail), null, Modifier.fillMaxSize())
            val w = maxWidth
            val h = maxHeight
            choices.forEachIndexed { index, activity ->
                if (activity != null) {
                    val label = listOf("Last", "Now", "Idea")[index]
                    val shortName = when (activity.id) {
                        PORTRAITS -> "Portraits"
                        SONG_SWAP -> "Song swap"
                        "time-3-v1" -> "Coffee"
                        "new-1-v1" -> "Cooking"
                        "play-4-v1" -> "Dance"
                        else -> label
                    }
                    val color = listOf(ChallengePalette.mint, ChallengePalette.peach, ChallengePalette.yellow)[index]
                    val icon = listOf(Icons.Outlined.Check, Icons.Outlined.FavoriteBorder, Icons.Outlined.Lightbulb)[index]
                    val edge = if (index == focus) ChallengePalette.rust(MaterialTheme.colorScheme) else ChallengePalette.paper
                    val showText = LocalDensity.current.fontScale <= 1.25f && w >= 310.dp
                    Column(Modifier.offset(w * listOf(.22f, .59f, .82f)[index] - 43.dp,
                        h * listOf(.67f, .46f, .20f)[index] - 24.dp).width(86.dp)
                        .clickable { focus = index }
                        .semantics { selected = index == focus; contentDescription = "$label · ${activity.title}" },
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(icon, null, Modifier.size(48.dp).background(color, CircleShape)
                            .border(if (index == focus) 4.dp else 2.dp, edge, CircleShape).padding(12.dp),
                            tint = ChallengePalette.ink.first())
                        if (showText) Text(shortName, style = MaterialTheme.typography.bodySmall,
                            color = ChallengePalette.ink.first(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 3.dp).background(ChallengePalette.paper,
                                MaterialTheme.shapes.pill).padding(horizontal = 7.dp, vertical = 2.dp))
                    }
                }
            }
        }
        Surface(Modifier.fillMaxWidth().offset(y = (-18).dp), shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.background) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                choices[focus]?.let { idea ->
                    val item = when (focus) { 0 -> past; 1 -> current; else -> null }
                    Text(item?.let(::challengeStatus) ?: "An idea for later", style = MaterialTheme.typography.labelSmall,
                        color = ChallengePalette.rust(MaterialTheme.colorScheme))
                    Text(idea.title, style = MaterialTheme.typography.headlineSmall)
                    Text(idea.description, style = MaterialTheme.typography.bodyMedium)
                    ActionPill(if (item == null) "See the idea" else if (item.live) "Open challenge" else "Remember this day",
                        { if (item == null) select(idea) else open(item.id) }, enabled = !state.busy)
                }
                if (past == null && state.history.items.isEmpty() && !state.busy && state.error == null) {
                    Text("Your first shared challenge will appear here.", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
