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

import androidx.compose.animation.core.*
import com.srisu.srisu.features.chat.matrix.presentation.SONG_PREFIX
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable internal fun Instructions(activity: ChallengeActivity) {
    var expanded by rememberSaveable(activity.id) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        activity.steps.forEachIndexed { index, step ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text((index + 1).toString(), Modifier.background(ChallengeWash.Rose.tint(MaterialTheme.colorScheme),
                    CircleShape).padding(horizontal = 8.dp, vertical = 2.dp), style = MaterialTheme.typography.labelMedium)
                Text(step, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            }
        }
        TextButton({ expanded = !expanded }) {
            Text("Try it another way")
            Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null)
        }
        if (expanded) Text(activity.alternative, style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer,
                MaterialTheme.shapes.medium).padding(14.dp))
    }
}

@Composable private fun ParticipantPair(state: ChallengeState, session: ChallengeSession) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        state.home?.members?.sortedByDescending { it.id == state.account }?.forEach { person ->
            val mine = person.id == state.account
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Image(painterResource(if (mine) Res.drawable.challenge_you else Res.drawable.challenge_partner),
                    null, Modifier.size(90.dp, 66.dp))
                Text(if (mine) "You" else state.partnerLabel, style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center)
                Text(when (person.id) {
                    in session.pausedBy -> "Paused"
                    in session.confirmedBy -> "✓ Done"
                    else -> "Taking part"
                }, style = MaterialTheme.typography.labelMedium, color = ChallengePalette.leaf(MaterialTheme.colorScheme),
                    modifier = Modifier.background(ChallengePalette.leaf(MaterialTheme.colorScheme).copy(alpha = .10f),
                        MaterialTheme.shapes.pill).padding(horizontal = 10.dp, vertical = 5.dp))
            }
        }
    }
}

@Composable private fun SongList(state: ChallengeState, songs: ChallengeSongs, chat: (String?) -> Unit, add: () -> Unit) {
    val session = state.session ?: return
    Column {
        listOf(songs.partner, songs.mine).forEachIndexed { index, song ->
            val mine = index == 1
            val done = (if (mine) state.account else state.partner?.id) in session.confirmedBy
            val editable = mine && song == null && session.state == "active" && session.roomId != null
            if (mine) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().clickable(enabled = state.canAct, onClick = { if (editable) add() else chat(if (mine) songs.mineEvent else songs.partnerEvent) })
                .padding(vertical = 11.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (song != null) Image(painterResource(if (mine) Res.drawable.challenge_cover_b else Res.drawable.challenge_cover_a),
                    null, Modifier.size(48.dp).clip(MaterialTheme.shapes.field))
                else Icon(if (editable) Icons.Outlined.Add else Icons.Outlined.MusicNote, null,
                    Modifier.size(48.dp).border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.field).padding(13.dp))
                Column(Modifier.weight(1f)) {
                    Text(song ?: if (mine) "Your song" else "${state.partnerLabel}’s song",
                        style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text(when {
                        song != null -> (if (mine) "You" else state.partnerLabel) + " · Read the note in chat"
                        done -> "Done · Open chat"
                        editable -> "Send a song or listen together"
                        else -> "Open chat"
                    }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (done) Icon(Icons.Outlined.CheckCircle, "Done", tint = ChallengePalette.leaf(MaterialTheme.colorScheme))
                else Icon(Icons.Outlined.ChevronRight, null)
            }
        }
    }
}

// Rotate only the two highlights. The Lovebirds label stays upright.
@Composable private fun RecordPlayer() {
    Box(Modifier.fillMaxWidth().aspectRatio(390f / 267f)) {
        Image(painterResource(Res.drawable.challenge_record), null, Modifier.matchParentSize())
        val motion = rememberCoroutineScope().coroutineContext[MotionDurationScale]
        if ((motion?.scaleFactor ?: 1f) > 0f) {
            val rotation = rememberInfiniteTransition(label = "Record").animateFloat(
                initialValue = 0f, targetValue = 360f,
                animationSpec = infiniteRepeatable(tween(27000, easing = LinearEasing)), label = "Record sheen")
            Canvas(Modifier.matchParentSize()) {
                val unit = size.width / 390f
                val pivot = Offset(173f, 133f) * unit
                val radius = 65f * unit
                rotate(rotation.value, pivot) {
                    repeat(2) { side ->
                        drawArc(ChallengePalette.paper.copy(alpha = .10f), side * 180f, 13f, false,
                            pivot - Offset(radius, radius), androidx.compose.ui.geometry.Size(radius * 2, radius * 2),
                            style = Stroke(width = 38f * unit))
                    }
                }
            }
        }
    }
}

internal typealias Contribution = suspend (ChallengeSession, String?, List<PenLine>) -> Unit

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun InSync(state: ChallengeState, session: ChallengeSession, songs: ChallengeSongs,
    onAction: (String) -> Unit, onChat: () -> Unit, onMoment: (Long) -> Unit,
    onBrowse: (Boolean) -> Unit, share: Contribution?, songChat: (String?) -> Unit) {
    val activity = session.activity
    val completed = session.state == "completed"
    val active = session.state == "active"
    val invited = session.state == "invited"
    val song = (active || completed) && activity.id == SONG_SWAP
    val portrait = active && activity.id == PORTRAITS
    val available = session.roomId != null && share != null
    val mine = state.account in session.confirmedBy
    var editor by remember(session.id, session.state) { mutableStateOf(false) }
    var how by rememberSaveable(session.id) { mutableStateOf(false) }
    var contributed by rememberSaveable(session.id) { mutableStateOf(false) }
    val caption = when {
        completed -> "You both did it"
        invited -> if (session.creator == state.account) "Invitation sent" else "${state.partnerLabel} invited you"
        song -> "Little gestures · ${activity.minutes} min"
        active && mine -> "Your part is done"
        active && session.confirmedBy.isNotEmpty() -> "${state.partnerLabel} did their part"
        active -> "In progress"
        else -> challengeStatus(session)
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        if (song && active) RecordPlayer()
        else if (invited || !session.live) Image(painterResource(if (completed) Res.drawable.challenge_pair
            else Res.drawable.challenge_invite), null, Modifier.fillMaxWidth().aspectRatio(330f / 131f))
        Heading(caption, activity.title, when {
            song && active -> "Pick a song that reminds you of each other. Tell each other why."
            completed -> "A little experience to keep in your shared history."
            else -> activity.meta()
        })
        if (song) SongList(state, songs, songChat) { editor = true }
        else if (active || session.state == "paused") ParticipantPair(state, session)
        if (invited) Text(activity.description, style = MaterialTheme.typography.bodyLarge)
        if ((active && !song) || invited) Instructions(activity)
        if (session.allows("accept", state.account)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionPill("Let’s do it", { onAction("accept") }, Modifier.weight(1f), state.canAct)
                ActionPill("Not this time", { onAction("decline") }, Modifier.weight(1f), state.canAct, secondary = true)
            }
        } else if (invited) Text("Waiting for ${state.partnerLabel} to decide.", style = MaterialTheme.typography.bodyMedium)
        if (active) {
            val prompt = available && !mine && !contributed && (portrait || (song && songs.mine == null))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (prompt) ActionPill(if (song) "Add my song" else "Draw ${state.partnerLabel}",
                    { editor = true }, Modifier.weight(1f), state.canAct, if (song) Icons.Outlined.MusicNote else Icons.Outlined.Edit)
                else ActionPill(if (mine) "Undo my part" else "I’ve done my part",
                    { onAction(if (mine) "unconfirm" else "confirm") }, Modifier.weight(1f), state.canAct,
                    if (mine) Icons.Outlined.Undo else Icons.Outlined.Check, secondary = mine)
                FilledTonalIconButton(onChat, enabled = state.canAct, modifier = Modifier.size(48.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = MaterialTheme.colorScheme.onSurface)) { Icon(Icons.Outlined.ChatBubbleOutline, "Continue in chat") }
            }
            if (prompt || song || (portrait && available)) FlowRow(horizontalArrangement = Arrangement.Center) {
                if (prompt) TextButton({ onAction("confirm") }, enabled = state.canAct) { Text("I did it offline") }
                if (song) TextButton({ how = !how }) { Text(if (how) "Hide instructions" else "How to play") }
                if (portrait && !prompt && available) TextButton({ editor = true }, enabled = state.canAct) { Text("Sketchbook") }
            }
            if (song && how) Instructions(activity)
            if (mine) Text("${state.partnerLabel} can finish in their own time.", style = MaterialTheme.typography.bodyMedium)
        } else {
            if (session.state == "paused") {
                Text("Each of you can resume your own pause. Your progress is saved.")
                if (session.allows("resume", state.account))
                    ActionPill("I’m ready to resume", { onAction("resume") }, enabled = state.canAct)
                else ActionPill("Pause for me too", { onAction("pause") }, enabled = state.canAct, secondary = true)
            }
            if (completed) ActionPill("Share a Moment", { onMoment(session.couple) }, enabled = state.canAct, symbol = Icons.Outlined.PhotoCamera)
            if (!session.live) {
                TextButton({ onBrowse(false) }, enabled = state.canAct) { Text("Find our next challenge"); Icon(Icons.AutoMirrored.Outlined.ArrowForward, null) }
                TextButton({ how = !how }) { Text(if (how) "Hide instructions" else "Revisit the activity") }
                if (how) Instructions(activity)
            }
            TextButton(onChat, enabled = state.canAct) { Text("Continue in chat") }
        }
    }
    if (editor && share != null && available) {
        ContributionEditor(session, state.partnerLabel, state.canAct, share,
            close = { editor = false }, sent = { contributed = true; editor = false; onChat() })
    }
}

@Composable private fun ContributionEditor(session: ChallengeSession, partner: String, enabled: Boolean, share: Contribution,
    close: () -> Unit, sent: () -> Unit) {
    var song by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val lines = remember { mutableStateListOf<PenLine>() }
    val portrait = session.activity.id == PORTRAITS
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = { if (!busy) close() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.windowInsetsPadding(WindowInsets.safeDrawing).imePadding().padding(12.dp)
            .widthIn(max = 410.dp).fillMaxWidth(), shape = MaterialTheme.shapes.large) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Heading(if (portrait) "Two-minute portraits" else "Song swap",
                    if (portrait) "Draw $partner" else "What reminds you of $partner?")
                if (portrait) PortraitPad(lines, !busy)
                else {
                    OutlinedTextField(song, { song = it.replace('\n',' ').take(160) }, Modifier.fillMaxWidth(),
                        enabled = !busy, label = { Text("Song and artist") }, singleLine = true)
                    OutlinedTextField(note, { note = it.take(500) }, Modifier.fillMaxWidth(),
                        enabled = !busy, label = { Text("Why this one?") }, minLines = 2, maxLines = 4)
                }
                Text("Only in your private chat. You’ll still confirm your part separately.", style = MaterialTheme.typography.bodyMedium)
                if (failed) Text("Couldn’t add this to chat. Check your connection and the challenge before trying again.",
                    color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                ActionPill(if (busy) "Adding to chat…" else "Send in chat", {
                    if (!busy) {
                        busy = true
                        scope.launch {
                            try {
                                share(session, if (portrait) null else "$SONG_PREFIX${song.trim()}\n${note.trim()}", lines.map { it.copy(points = it.points.toList()) })
                                sent()
                            } catch (cancel: CancellationException) { throw cancel }
                            catch (_: Exception) { failed = true }
                            finally { busy = false }
                        }
                    }
                }, enabled = enabled && !busy && (if (portrait) lines.isNotEmpty() else song.isNotBlank() && note.isNotBlank()),
                    symbol = Icons.Outlined.Send)
                TextButton(close, enabled = !busy, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Cancel") }
            }
        }
    }
}

@Composable private fun PortraitPad(lines: MutableList<PenLine>, enabled: Boolean) {
    var pen by remember { mutableIntStateOf(0) }
    Canvas(Modifier.fillMaxWidth().aspectRatio(310f / 290f).clip(MaterialTheme.shapes.medium)
        .semantics { contentDescription = "Draw on the paper with your finger" }
        .pointerInput(enabled) {
            if (enabled) detectTapGestures { lines.add(PenLine(pen, listOf(it * (310f / size.width)))) }
        }
        .pointerInput(enabled) {
            if (enabled) {
                var points = mutableStateListOf<Offset>()
                detectDragGestures(onDragStart = {
                    points = mutableStateListOf(it * (310f / size.width))
                    lines.add(PenLine(pen, points))
                }) { change, _ ->
                    change.consume()
                    points.add(change.position * (310f / size.width))
                }
            }
        }) { paintPortrait(lines) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        ChallengePalette.ink.forEachIndexed { index, color ->
            IconButton({ pen = index }, enabled = enabled, modifier = Modifier.size(44.dp).semantics {
                selected = pen == index
                contentDescription = listOf("Ink", "Coral", "Jade", "Violet")[index]
            }) {
                Box(Modifier.size(30.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
                    if (pen == index) Icon(Icons.Outlined.Check, null, tint = ChallengePalette.paper)
                }
            }
        }
        IconButton({ lines.removeLastOrNull() }, enabled = enabled && lines.isNotEmpty()) { Icon(Icons.Outlined.Undo, "Undo stroke") }
    }
}
