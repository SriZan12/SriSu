package com.srisu.srisu.features.sparks.presentation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.srisu.srisu.core.identity.partnerDisplayName
import com.srisu.srisu.features.chat.matrix.SparkRecoveryStatus
import com.srisu.srisu.features.sparks.data.*
import com.srisu.srisu.theme.HomeSpace as Q
import com.srisu.srisu.theme.QuestionsStyle as QS

@Composable internal fun PreviewPane(state: SparkState, deck: SparkDeck, prompt: SparkQuestion, move: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().background(Q.warm, QS.hero).padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        MoodArt(deck.id, 115)
        Caption(if (prompt.choices.isNotEmpty()) "Quick pick" else when (deck.id) {
            "playful" -> "Choose a side"
            "memories" -> "Bring back a detail"
            "romance" -> "Leave a love note"
            "future" -> "Dream together"
            INTIMACY -> "Adults only · Optional"
            else -> "Take your time"
        })
        Text(prompt.text, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        if (prompt.choices.isNotEmpty()) Text(
            (if (prompt.choices == listOf("@members")) state.home?.members.orEmpty().map { it.name } else prompt.choices).joinToString(" · "),
            textAlign = TextAlign.Center, color = Q.muted, style = MaterialTheme.typography.bodyMedium)
    }
    if (deck.questions.size > 1) FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically) {
        TextButton({ move(-1) }, enabled = !state.busy && !state.startPending) { Text("‹  Previous") }
        Text("${deck.questions.indexOf(prompt) + 1} of ${deck.questions.size}", color = Q.muted)
        TextButton({ move(1) }, enabled = !state.busy && !state.startPending) { Text("Next  ›") }
    }
    if (state.home?.active == null) Text("You each reply separately. Both replies open together.", color = Q.muted, textAlign = TextAlign.Center)
}

@Composable internal fun IntimacyPane(state: SparkState, preference: (Boolean) -> Unit, off: () -> Unit,
    back: () -> Unit, navigate: (QuestionPage, String?) -> Unit) {
    val access = state.home?.intimacy
    MoodArt(INTIMACY, 112)
    Caption("Optional · 18+")
    Text(when {
        access?.available == true -> "You both opted in"
        access?.enabled == true -> "Your preference is on"
        else -> "Only if you both want to"
    }, textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineMedium)
    Text("Private prompts about desire, comfort and boundaries. Choosing a prompt never means agreeing to an activity.", textAlign = TextAlign.Center)
    Text("Both adults choose independently. No requests or reminders. Either person can turn this off.", color = Q.muted, textAlign = TextAlign.Center)
    when {
        access?.available == true -> MainAction("Browse Intimacy", { navigate(QuestionPage.TOPIC, INTIMACY) })
        access?.eligible != true -> Text("Available to adults with a birth date on their profile.", textAlign = TextAlign.Center)
        access.enabled -> MainAction("Back to Duets", back)
        else -> MainAction("I’m 18+ and want to opt in", { preference(true) }, !state.busy && state.fresh)
    }
    if (access?.enabled == true) TextButton(off, enabled = !state.busy) { Text("Turn off for me") }
    else TextButton(back) { Text("Maybe later") }
}

@Composable internal fun PickOptions(state: SparkState, pick: (Int) -> Unit) {
    val choices = state.picks
    if (choices.isEmpty()) return
    val members = state.home?.members.orEmpty()
    val large = LocalDensity.current.fontScale > 1.3f
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = if (large) 1 else choices.size) {
        choices.forEachIndexed { index, label ->
            val selected = state.draft.pick == index
            Surface(selected = selected, onClick = { pick(index) }, enabled = state.canEdit,
                modifier = Modifier.weight(1f), color = if (selected) letterPaper() else Q.warm,
                border = if (selected) BorderStroke(2.dp, Q.ink) else null, shape = QS.inset) {
                Column(Modifier.padding(horizontal = 6.dp, vertical = 13.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (state.prompt?.choices == listOf("@members")) MemberAvatar(members[index], 43)
                    else Icon(Icons.Outlined.FavoriteBorder, null, Modifier.size(19.dp))
                    Text(label + if (selected) " ✓" else "", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable internal fun PrivateGuess(state: SparkState, partner: String, guess: (Int?) -> Unit) {
    val choices = state.picks
    if (state.session?.deck == "playful" && choices.isNotEmpty()) {
        var guessing by remember(state.session.id) { mutableStateOf(state.draft.guess != null) }
        if (!guessing) TextButton({ guessing = true }) { Text("Guess $partner’s pick · Optional") }
        else {
            Text("What will $partner pick? · Only you see this", color = Q.muted, style = MaterialTheme.typography.bodyMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                choices.forEachIndexed { i, label ->
                    val selected = state.draft.guess == i
                    FilterChip(selected, { guess(if (selected) null else i) }, label = { Text(label) }, enabled = state.canEdit,
                        shape = Q.pill, colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Q.ink, selectedLabelColor = Q.paper))
                }
            }
        }
    }
}

@Composable private fun letterPaper() = if (Q.paper.luminance() < .5f) QS.stationeryDark else QS.stationery

@Composable private fun Letter(member: SparkMember, own: Boolean, text: String) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(230)) }
    Column(Modifier.fillMaxWidth().graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 6.dp.toPx()
    }.background(if (own) Q.warm else letterPaper(), QS.row).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MemberAvatar(member, 26)
            Text(if (own) "You" else partnerDisplayName(member.id, member.name), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            Icon(if (own) Icons.Outlined.MailOutline else Icons.Outlined.FavoriteBorder, null, Modifier.size(17.dp))
        }
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable internal fun ReplyPane(state: SparkState, draft: (String) -> Unit, pick: (Int) -> Unit, guess: (Int?) -> Unit,
    compactFooter: Boolean, keys: () -> Unit, recover: () -> Unit, chat: () -> Unit, follow: (SparkSession) -> Unit) {
    val session = state.session ?: return
    val members = state.home?.members.orEmpty().sortedBy { it.id != state.account }
    val partner = members.firstOrNull { it.id != state.account }?.let { partnerDisplayName(it.id, it.name, session.couple) } ?: "your partner"
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        MoodArt(session.deck, 64)
        Caption(session.deck)
        Text(session.question, Modifier.widthIn(max = 316.dp), textAlign = TextAlign.Center,
            style = MaterialTheme.typography.headlineMedium, fontSize = QS.compactPrompt, lineHeight = QS.leading)
    }
    when {
        session.state == "skipped" -> Note("Taking a breather", "Unrevealed replies have been removed.", Icons.Outlined.MailOutline)
        session.revealed -> {
            if (session.submittedBy.size != 2 || !session.submittedBy.all { it in state.answers }) {
                Text("Both answers are submitted")
                if (state.keyError) KeyNotice(state.secure, recover, keys)
                else Note("Opening your answers", "Your answers stay encrypted while this device syncs its keys.", Icons.Outlined.Lock)
            } else {
                val picks = members.mapNotNull { member -> state.answers[member.id]?.let(state::pickOf) }
                if (picks.size == 2) {
                    Text(if (picks.first() == picks.last()) "Both picked ${state.picks[picks.first()]}" else "Two different picks",
                        style = MaterialTheme.typography.titleMedium)
                    state.privateGuess?.takeIf { it in state.picks.indices }?.let {
                        Text(if (it == picks.last()) "You guessed $partner’s pick!" else "You guessed ${state.picks[it]}. $partner chose ${state.picks[picks.last()]}.",
                            color = Q.muted, textAlign = TextAlign.Center)
                    }
                }
                members.forEach { member -> state.answers[member.id]?.let { Letter(member, member.id == state.account, state.pretty(it)) } }
                duetFollowUp(session.questionId)?.let { line ->
                    Text("Write back in chat", style = MaterialTheme.typography.bodyMedium, color = Q.muted)
                    OutlinedButton({ follow(session) }, Modifier.fillMaxWidth()) {
                        Text("“$line”", Modifier.weight(1f), textAlign = TextAlign.Center)
                        Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(18.dp))
                    }
                }
                MainAction("Continue in chat", chat, icon = Icons.Outlined.ChatBubbleOutline)
            }
        }
        session.submitted(state.account) -> {
            members.find { it.id == state.account }?.let { me -> state.answers[me.id]?.let { Letter(me, true, state.pretty(it)) } }
            if (state.keyError) KeyNotice(state.secure, recover, keys)
            Text("Waiting for $partner", style = MaterialTheme.typography.titleMedium)
            Text("Your reply stays sealed until you both answer. There’s no deadline.", textAlign = TextAlign.Center, color = Q.muted)
        }
        else -> {
            PickOptions(state, pick)
            AnswerEditor(state, draft)
            PrivateGuess(state, partner, guess)
            if (state.picks.isEmpty()) {
                val hints = when (session.questionId) {
                    "memories-1-v2", "memories-1-v1" -> listOf("The day we…", "I can still hear…")
                    "romance-1-v2" -> listOf("you look at me…", "you reach for…")
                    "memories-2-v2" -> listOf("Your smile…", "The way you…")
                    "playful-3-v1" -> listOf("A tiny shop selling…")
                    else -> listOf("I think of…", "For me, it’s…")
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    hints.forEach { label -> OutlinedButton({ draft(state.draft.text + label.removeSuffix("…") + " ") }, enabled = state.canEdit) { Text(label) } }
                }
            }
            if (compactFooter) SealNotice(state)
            if (!state.secure) Note("Connecting your private space", if (state.secureConnecting) "Connecting to secure chat…" else state.secureMessage ?: "Reconnect before submitting. Your draft is kept.",
                Icons.Outlined.Lock, if (state.secureConnecting) null else "Reconnect secure chat", keys)
        }
    }
    if (state.backupPending || state.recovery.status == SparkRecoveryStatus.NotSetUp)
        TextButton(recover, enabled = state.secure) { Text(if (state.backupPending) "Backup needs attention" else "Protect your answers for your next phone") }
}


@Composable internal fun SealNotice(state: SparkState) {
    val round = state.session ?: return
    val partner = state.home?.members?.firstOrNull { it.id != state.account }
        ?.let { partnerDisplayName(it.id, it.name, round.couple) } ?: "your partner"
    Text(if (round.submittedBy.isEmpty()) "Your note stays sealed until $partner answers. You can’t edit a sealed note."
        else "$partner has answered. Both notes will open. You can’t edit a sealed note.",
        Modifier.fillMaxWidth().padding(bottom = 6.dp), style = MaterialTheme.typography.bodySmall,
        color = Q.muted, textAlign = TextAlign.Center)
}
