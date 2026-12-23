package com.srisu.srisu.features.home.dashboard.screen

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.srisu.srisu.features.chat.matrix.MatrixChatAvailability
import com.srisu.srisu.features.home.dashboard.components.*
import com.srisu.srisu.features.home.dashboard.state.*
import com.srisu.srisu.features.moments.data.Moment
import com.srisu.srisu.theme.BetweenUs as B
import com.srisu.srisu.theme.HomeSpace as H
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.painterResource
import srisu.composeapp.generated.resources.*

@Composable
internal fun BetweenNotes(c: HomeCoupleUi, load: HomeImageLoader, actions: HomeActions,
                          interactions: HomeInteractions, retry: () -> Unit, compact: Boolean) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val labels = listOf("Question", "Moment", "Message")
    val icons = listOf(Res.drawable.between_spark, Res.drawable.between_mom, Res.drawable.between_chat)
    val scale = LocalDensity.current.fontScale
    val large = scale > 1.3f
    val style = if (large) MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold) else B.label
    val measure = androidx.compose.ui.text.rememberTextMeasurer()
    val widest = remember(measure, style) { labels.maxOf { measure.measure(it, style).size.width } }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val room = maxWidth / 3
        val words = with(LocalDensity.current) { widest.toDp() }
        val iconsFit = !large && !compact && room >= words + 33.dp
        val dotsFit = room >= words + 12.dp
        FlowRow(Modifier.fillMaxWidth(), maxItemsInEachRow = if (room >= words) 3 else 2) {
            labels.forEachIndexed { i, label ->
                val unread = (i == 1 && c.momentsFresh && c.moments.any { !it.own && it.hasUnseen }) ||
                    (i == 2 && c.unread == true)
                val tint = if (selected == i) H.ink else H.muted
                Box(Modifier.weight(1f).heightIn(min = 48.dp).clickable(role = Role.Tab) { selected = i }
                    .semantics {
                        this.selected = selected == i
                        if (unread) stateDescription = "Unread"
                    }, contentAlignment = Alignment.Center) {
                    Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        if (iconsFit) Icon(painterResource(icons[i]), null, Modifier.size(16.dp), tint)
                        Text(label, Modifier.weight(1f, fill = false), style = style, color = tint)
                        if (unread && dotsFit) Box(Modifier.size(6.dp).background(B.accent, CircleShape))
                    }
                    if (unread && !dotsFit) Box(Modifier.align(Alignment.TopCenter).size(6.dp).background(B.accent, CircleShape))
                    if (selected == i) Box(Modifier.align(Alignment.BottomCenter).width(23.dp).height(3.dp).background(H.ink, H.pill))
                }
            }
        }
    }
    AnimatedContent(selected, modifier = Modifier.padding(horizontal = 2.dp).padding(top = 10.dp, bottom = 6.dp)
        .testTag("home-notes").homeSwipe(c.id) { selected = (selected + it).coerceIn(0, 2) },
        transitionSpec = {
            val direction = if (targetState > initialState) 1 else -1
            (slideInHorizontally(tween(230)) { direction * it / 4 } + fadeIn(tween(190))) togetherWith
                (slideOutHorizontally(tween(180)) { -direction * it / 4 } + fadeOut(tween(140)))
        }, label = "Shared updates") { page ->
        val color = B.note(page)
        Box {
            Box(Modifier.matchParentSize().padding(horizontal = 7.dp).offset(y = 5.dp).rotate(-1.6f)
                .background(B.backing(page), H.card))
            Column(Modifier.fillMaxWidth().background(color, H.card).heightIn(min = 151.dp)
                .padding(horizontal = if (compact) 14.dp else 17.dp, vertical = 13.dp),
                verticalArrangement = Arrangement.SpaceBetween) {
                when (page) {
                    0 -> QuestionNote(c, load, actions, retry, compact)
                    1 -> MomentNote(c, load, actions, interactions, retry)
                    2 -> MessageNote(c, load, actions)
                }
            }
        }
    }
}

@Composable
private fun QuestionNote(c: HomeCoupleUi, load: HomeImageLoader, actions: HomeActions, retry: () -> Unit, compact: Boolean) {
    when (val daily = c.question) {
        HomeSection.Loading -> HomeQuestionSkeleton(compact)
        HomeSection.Failed -> RetryRow("Your question couldn’t refresh.", retry)
        HomeSection.Empty -> RetryRow("Your question isn’t available yet.", retry)
        is HomeSection.Ready -> {
            val q = daily.value.session
            val mine = q.submitted(c.account)
            val theirs = q.submitted(c.partner.id)
            val locked = q.open && theirs && !mine
            val open = { actions.onQuestion(q.id) }
            val status = when {
                q.revealed -> "Both answered"
                !q.open -> "Skipped together"
                mine -> "Waiting for ${c.partner.name}"
                theirs -> "${c.partner.name} answered"
                daily.value.carried -> "Still open"
                else -> "Both to answer"
            }
            Text(q.question, Modifier.fillMaxWidth().clickable(onClick = open).padding(top = 3.dp, bottom = 10.dp),
                style = if (compact) MaterialTheme.typography.titleLarge else B.title)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Row(Modifier.heightIn(min = 48.dp).padding(end = 5.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    if (!compact) PersonAvatar(c.partner, load, 26.dp)
                    Text(status, style = B.caption)
                }
                SpaceButton(when {
                    q.revealed -> "See your answers"
                    !q.open -> "View question"
                    mine -> "View my answer"
                    theirs -> "Answer to reveal"
                    else -> "Go first"
                }, open, dark = true, icon = if (locked) Icons.Outlined.Lock else null)
            }
            if (!c.questionFresh) RetryRow("Question hasn’t refreshed. Open it to check the latest state.", retry)
        }
    }
}

@Composable
private fun MessageNote(c: HomeCoupleUi, load: HomeImageLoader, actions: HomeActions) {
    val message = c.conversation
    val ready = c.chatAvailability is MatrixChatAvailability.Ready
    val open = { if (message != null) actions.onChatMessage(message.messageId) else actions.onChat() }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PersonAvatar(c.partner, load, 28.dp)
        Text(c.partner.name, Modifier.weight(1f, false), style = MaterialTheme.typography.titleMedium)
        Text(if (ready) message?.let { age(it.timestampMillis) ?: it.sentAt }.orEmpty() else if (message != null) "Last synced" else "",
            style = B.caption)
    }
    Text(message?.text ?: when {
        ready -> "Send a little hello"
        c.chatAvailability is MatrixChatAvailability.Loading -> "Checking your conversation…"
        else -> "Chat couldn’t refresh. Open chat to reconnect."
    }, Modifier.fillMaxWidth().clickable(onClick = open).padding(vertical = 5.dp), style = B.section,
        maxLines = 2, overflow = TextOverflow.Ellipsis)
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(onClick = open, contentPadding = PaddingValues(0.dp)) {
            Icon(painterResource(Res.drawable.between_reply), null, Modifier.size(17.dp))
            Text(if (message != null) " Reply in chat" else " Open chat", style = B.label)
        }
        if (ready && c.unread == false && c.questionFresh && c.pendingInvitations == 0) TextButton({ actions.onDraft("thinking") }) { Text("👋 Thinking of you", style = B.label) }
        TextButton(actions.onAsk) { Text("Ask", style = B.label) }
    }
}

private fun age(millis: Long): String? {
    if (millis <= 0) return null
    val minutes = (Clock.System.now().toEpochMilliseconds() - millis) / 60_000
    return when (minutes) {
        0L -> "Now"
        in 1L..59L -> "${minutes}m"
        in 60L..1439L -> "${minutes / 60}h"
        else -> null
    }
}

@Composable
private fun MomentNote(c: HomeCoupleUi, load: HomeImageLoader, actions: HomeActions,
                       interactions: HomeInteractions, retry: () -> Unit) {
    val item = c.moments.filter { it.activeCount > 0 }.minByOrNull { if (it.own) 1 else 0 }
    if (!c.momentsFresh) {
        RetryRow("Moments couldn’t refresh.", retry)
        return
    }
    if (item == null) {
        Row(Modifier.fillMaxWidth().heightIn(min = 124.dp).clickable { actions.onCreateMoment(c.id) },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Outlined.PhotoCamera, null)
            Column(Modifier.weight(1f)) {
                Text("Share a little of today", style = B.section)
                Text("Add a Moment", style = B.caption)
            }
            Icon(Icons.Outlined.Add, null)
        }
        return
    }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val active = lifecycle == Lifecycle.State.RESUMED
    val creator = item.person.id
    val open = { actions.onViewMoments(c.id, creator) }
    key(c.id, creator, item.activeCount, item.unseenCount, active) {
        var cover by remember { mutableStateOf<Moment?>(null) }
        LaunchedEffect(Unit) {
            if (!active) return@LaunchedEffect
            val started = kotlin.time.TimeSource.Monotonic.markNow()
            val result = interactions.cover(c.id, creator) ?: return@LaunchedEffect
            val lifetime = runCatching { Instant.parse(result.expiresAt) - Instant.parse(result.serverTime) - started.elapsedNow() }.getOrNull()
                ?: return@LaunchedEffect
            if (lifetime.isPositive()) {
                cover = result
                delay(lifetime)
                cover = null
            }
        }
        val moment = cover
        val url = moment?.photos?.firstOrNull()?.image
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val edge = (maxWidth * .36f).coerceIn(76.dp, 110.dp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Box(Modifier.rotate(-5f).clickable(onClick = open)) {
                    val frame = Modifier.shadow(4.dp, B.photoShape).background(H.artPaper).padding(5.dp)
                    if (url != null) com.srisu.srisu.features.moments.presentation.GuardedMomentImage(url, load, "Open Moment", frame.size(edge).clip(B.photoShape))
                    else Box(frame.size(edge).background(H.warm), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.PhotoLibrary, "Open Moment")
                    }
                    Image(painterResource(Res.drawable.between_stamp), null, Modifier.size(29.dp).align(Alignment.TopEnd).offset(5.dp, (-6).dp))
                }
                Column(Modifier.weight(1f)) {
                    val time = moment?.let { runCatching { age(Instant.parse(it.publishedAt).toEpochMilliseconds()) }.getOrNull() }
                    Text((if (item.own) "You" else item.person.name) + (time?.let { " · $it" } ?: ""), style = B.caption)
                    Text(moment?.caption?.takeIf(String::isNotBlank) ?: if (item.own) "Your latest Moment" else "View Moment",
                        Modifier.clickable(onClick = open).padding(top = 4.dp), style = B.section, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    if (moment != null && !item.own && moment.canReply) {
                        TextButton({ actions.onMomentReply(c.id, moment.id) }, contentPadding = PaddingValues(0.dp)) {
                            Icon(painterResource(Res.drawable.between_reply), null, Modifier.size(17.dp))
                            Text(" Reply", style = B.label)
                        }
                    } else TextButton(open, contentPadding = PaddingValues(0.dp)) { Text("Open →", style = B.label) }
                }
            }
        }
    }
}
