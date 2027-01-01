@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.srisu.srisu.features.chat.matrix.presentation

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import com.srisu.srisu.features.challenges.presentation.ChallengeViewModel
import com.srisu.srisu.features.chat.matrix.MatrixChatMessage
import com.srisu.srisu.features.chat.matrix.MatrixMessageDelivery
import com.srisu.srisu.features.couplechat.presentation.*
import com.srisu.srisu.features.moments.presentation.MomentLifecycle
import com.srisu.srisu.features.plans.presentation.*
import com.srisu.srisu.features.sparks.presentation.*
import com.srisu.srisu.theme.*
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.viewmodel.koinViewModel
import srisu.composeapp.generated.resources.*

/** Only the card opened by the user owns a detail model. Closing also releases polling and Matrix ownership. */
@Composable
internal fun ChatActivitySheet(
    message: MatrixChatMessage, room: String, account: Long, partner: String, messages: List<MatrixChatMessage>,
    mode: GlowMode, close: () -> Unit, discuss: (String?) -> Unit, full: () -> Unit, reschedule: (Long) -> Unit,
    canDiscuss: Boolean = true, hasDraft: Boolean = false,
) {
    val owner = remember(message.id, account, room) {
        object : ViewModelStoreOwner { override val viewModelStore = ViewModelStore() }
    }
    DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
    val milestones = remember(owner) { kotlinx.coroutines.flow.MutableSharedFlow<RomanticEffect>(extraBufferCapacity = 1) }
    @Composable fun Milestone(done: Boolean, kind: GlowKind) {
        var previous by remember { mutableStateOf(done) }
        LaunchedEffect(done) {
            if (done && !previous) milestones.tryEmit(RomanticEffect(account, room, message.id, RomanticIntensity.DEEP, kind))
            previous = done
        }
    }
    val spark = message.sparkReference
    val plan = message.planReference
    val challenge = message.challengeReference
    val title = when {
        spark != null -> "A Duet"
        plan != null -> "Our date"
        else -> "Challenge"
    }
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = ChatShareTokens.sheetShape, containerColor = MaterialTheme.colorScheme.surface) {
        Box(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 540.dp).fillMaxWidth().imePadding()) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
                .padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = close) { Icon(Icons.Outlined.Close, "Close") }
                }
                when {
                    spark != null -> {
                        val vm = koinViewModel<SparkViewModel>(viewModelStoreOwner = owner)
                        val state by vm.state.collectAsState()
                        LaunchedEffect(vm) { vm.open(spark.id) }
                        MomentLifecycle(vm::visible)
                        val session = state.session?.takeIf { it.deck != INTIMACY && it.id == spark.id && it.couple == spark.couple &&
                            it.roomId == room && state.account == account }
                        if (ActivityReady(session != null, state.loading, state.error) { vm.refresh() } && session != null) {
                            Image(painterResource(Res.drawable.glow_pair), null, Modifier.align(Alignment.CenterHorizontally).width(108.dp))
                            Text(session.question, style = MaterialTheme.typography.titleLarge)
                            when {
                                session.revealed && state.answers.size == 2 -> {
                                    state.answers.forEach { (id, answer) ->
                                        Text(if (id == account) "You" else partner, style = MaterialTheme.typography.labelLarge)
                                        Text(state.pretty(answer), Modifier.fillMaxWidth().background(MaterialTheme.chatColors.sparkSurface,
                                            MaterialTheme.shapes.large).padding(14.dp))
                                    }
                                }
                                !session.open -> Text(when {
                                    !session.revealed -> "This Duet has ended."
                                    state.keyError -> "Open the full Duet to recover your answers."
                                    else -> "Opening your answers…"
                                })
                                session.submitted(account) -> Text("Waiting for $partner to answer.")
                                else -> {
                                    PickOptions(state, vm::pick)
                                    OutlinedTextField(state.draft.text, vm::draft, Modifier.fillMaxWidth(), minLines = 2,
                                        maxLines = 5, enabled = state.canEdit, label = { Text("Your answer") })
                                    PrivateGuess(state, partner, vm::guess)
                                    Text("Your answers stay private until you both answer.", style = MaterialTheme.typography.bodySmall)
                                    Button(vm::submit, Modifier.fillMaxWidth(), enabled = state.fresh && state.secure &&
                                        !state.busy && (state.reply() != null || state.draft.envelope != null)) {
                                        Text(if (state.draft.envelope != null) "Retry answer" else if (session.submittedBy.isEmpty()) "Answer" else "Answer & reveal")
                                    }
                                    if (!state.secure) Text(state.secureMessage ?: "Connecting to secure chat…")
                                }
                            }
                            Milestone(session.revealed && state.answers.size == 2, GlowKind.NIGHT)
                        }
                    }
                    plan != null -> {
                        val vm = koinViewModel<PlanViewModel>(viewModelStoreOwner = owner)
                        val state by vm.state.collectAsState()
                        LaunchedEffect(vm) { vm.open(plan.id) }
                        MomentLifecycle(vm::visible)
                        val date = state.plan?.takeIf { it.couple == plan.couple && it.id == plan.id &&
                            it.roomId == room && state.account == account }
                        if (ActivityReady(date != null, state.loading, state.error) { vm.refresh() } && date != null) {
                            Ticket(date,state)
                            if (date.change != null) CompareDates(date,state)
                            val location = date.change?.place ?: date.place
                            if (location.isNotBlank()) Text(location)
                            if (state.pending != null) Text("Open Plans to finish your pending change.")
                            if (date.allows("accept", account)) {
                                Button({ vm.action("accept") }, Modifier.fillMaxWidth(), enabled = state.canAct) { Text(if(date.change==null) "I’m in" else "Accept change") }
                            }
                            if (date.allows("propose", account)) {
                                OutlinedButton({ reschedule(date.id) }, Modifier.fillMaxWidth(), enabled = state.canAct) { Text("Another time") }
                            }
                            if (date.allows("decline", account)) {
                                TextButton({vm.action("decline")}, Modifier.fillMaxWidth(), enabled=state.canAct) {
                                    Text(if(date.change!=null && date.response=="yes") "Keep original" else "Can’t this time")
                                }
                            }
                            Milestone(date.state == "agreed", GlowKind.YEAR)
                        }
                    }
                    challenge != null -> {
                        val vm = koinViewModel<ChallengeViewModel>(viewModelStoreOwner = owner)
                        val state by vm.state.collectAsState()
                        LaunchedEffect(vm) { vm.open(challenge.id) }
                        MomentLifecycle(vm::visible)
                        val session = state.session?.takeIf { it.couple == challenge.couple && it.id == challenge.id &&
                            it.roomId == room && state.account == account }
                        if (ActivityReady(session != null, state.loading, state.error) { vm.refresh() } && session != null) {
                            Text(session.activity.title, style = MaterialTheme.typography.titleLarge)
                            Text(session.activity.description)
                            if (session.activity.id == "gestures-2-v1" && session.state in listOf("active", "completed")) {
                                SongSwap(message.id, partner, messages, session.state == "active" && canDiscuss && !hasDraft, discuss)
                                if (hasDraft && session.state == "active") Text("Finish your chat draft before adding a song.")
                            }
                            if (state.pending != null) Text("Open Challenges to finish your pending change.")
                            when {
                                session.allows("accept", account) -> Button({ vm.action("accept") }, Modifier.fillMaxWidth(),
                                    enabled = state.canAct) { Text("Join challenge") }
                                session.allows("confirm", account) -> Button({ vm.action("confirm") }, Modifier.fillMaxWidth(),
                                    enabled = state.canAct) { Text("I did it") }
                                else -> Text(when (session.state) {
                                    "invited", "active" -> "Waiting for $partner"
                                    "completed" -> "Done together"
                                    "paused" -> "Paused"
                                    else -> "This challenge has ended."
                                })
                            }
                            Milestone(session.state == "completed", GlowKind.SONG)
                        }
                    }
                }
                if (!canDiscuss) Text("Finish your current reply or attachment to discuss this in chat.")
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton({ discuss(null) }, enabled = canDiscuss) { Text("Discuss") }
                    TextButton(full) { Text(when {
                        spark != null -> "Open Duet"
                        plan != null -> "View plan"
                        else -> "View challenge"
                    }) }
                }
            }
            RomanticMessageOverlay(milestones, account, room, true, Modifier.matchParentSize(), mode)
        }
    }
}

@Composable
private fun ActivityReady(available: Boolean, loading: Boolean, error: String?, retry: () -> Unit): Boolean {
    when {
        loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
        error != null || !available -> {
            Text(error ?: "This activity is no longer available here.")
            TextButton(retry) { Text("Refresh") }
        }
        else -> return true
    }
    return false
}

@Composable
internal fun DateTicket(title: String, status: String, time: String? = null) {
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.large)
        .padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(status, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (time != null) Text(time, style = MaterialTheme.typography.bodySmall)
        }
        Image(painterResource(Res.drawable.glow_city), null, Modifier.fillMaxWidth(.32f))
    }
}

internal const val SONG_PREFIX = "🎶 "

internal fun List<MatrixChatMessage>.songReply(card: String, mine: Boolean): MatrixChatMessage? =
    lastOrNull { it.replyTo == card && it.mine == mine && !it.deleted && !it.unavailable &&
        it.delivery == MatrixMessageDelivery.SENT && it.body.startsWith(SONG_PREFIX) }
        ?.takeIf { it.songTitle() != null }

internal fun MatrixChatMessage.songTitle() = body.removePrefix(SONG_PREFIX).substringBefore('\n').takeIf(String::isNotBlank)

internal fun List<MatrixChatMessage>.sharedSong(card: String, mine: Boolean): String? =
    songReply(card, mine)?.songTitle()

@Composable
private fun SongSwap(card: String, partner: String, messages: List<MatrixChatMessage>, active: Boolean,
    discuss: (String?) -> Unit) {
    val mine = messages.sharedSong(card, true)
    val theirs = messages.sharedSong(card, false)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        listOf(partner to theirs, "You" to mine).forEachIndexed { index, (label, title) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().aspectRatio(1.35f), contentAlignment = Alignment.CenterEnd) {
                    Spacer(Modifier.fillMaxHeight(.92f).aspectRatio(1f).background(MaterialTheme.chatColors.text, CircleShape))
                    Image(painterResource(if (index == 0) Res.drawable.between_normal0 else Res.drawable.between_normal2),
                        null, Modifier.align(Alignment.CenterStart).fillMaxHeight().aspectRatio(1f).clip(MaterialTheme.shapes.small),
                        contentScale = ContentScale.Crop)
                    Image(painterResource(GlowKind.SONG.art), null, Modifier.align(Alignment.CenterStart).padding(12.dp)
                        .size(34.dp).background(MaterialTheme.colorScheme.surface, CircleShape).padding(5.dp))
                }
                Text(label, style = MaterialTheme.typography.titleSmall)
                Text(title ?: "No song in this thread yet", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    if (active) {
        var song by remember { mutableStateOf("") }
        var why by remember { mutableStateOf("") }
        OutlinedTextField(song, { song = it.take(160) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Your song") })
        OutlinedTextField(why, { why = it.take(500) }, Modifier.fillMaxWidth(), maxLines = 3, label = { Text("Why this one?") })
        OutlinedButton({ discuss(SONG_PREFIX + song.trim() + "\n" + why.trim()) }, Modifier.fillMaxWidth(),
            enabled = song.isNotBlank() && why.isNotBlank()) { Text("Add to chat draft") }
    }
}
