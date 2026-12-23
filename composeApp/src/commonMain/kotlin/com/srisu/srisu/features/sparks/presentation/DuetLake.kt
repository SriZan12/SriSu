package com.srisu.srisu.features.sparks.presentation

import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.srisu.srisu.components.NavigationBackButton
import com.srisu.srisu.core.identity.partnerDisplayName
import com.srisu.srisu.features.sparks.data.*
import com.srisu.srisu.theme.HomeSpace as Q
import com.srisu.srisu.theme.QuestionsStyle as QS
import org.jetbrains.compose.resources.painterResource
import srisu.composeapp.generated.resources.*

@Composable internal fun MoodArt(id: String, size: Int) {
    val image = when (id) {
        "playful" -> Res.drawable.duet_playful
        "memories" -> Res.drawable.duet_memories
        "romance" -> Res.drawable.duet_romance
        "deep" -> Res.drawable.duet_deep
        "future" -> Res.drawable.duet_future
        INTIMACY -> Res.drawable.duet_intimacy
        else -> null
    }
    if (image != null) Image(painterResource(image), null, Modifier.size(size.dp))
    else Icon(Icons.Outlined.FavoriteBorder, null, Modifier.size(size.dp))
}

@Composable internal fun Lake(tab: Boolean, back: () -> Unit, navigate: (QuestionPage, String?) -> Unit) {
    val night = Q.paper.luminance() < .5f
    val scale = rememberCoroutineScope().coroutineContext[MotionDurationScale]
    val moving = !androidx.compose.ui.platform.LocalInspectionMode.current && scale?.scaleFactor != 0f
    Column(Modifier.background(if (night) QS.dusk else QS.dawn).statusBarsPadding()) {
        Box(Modifier.fillMaxWidth().aspectRatio(390f / 218f)) {
            Image(painterResource(if (night) Res.drawable.duet_night else Res.drawable.duet_day),
                null, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
            val transition = if (moving) rememberInfiniteTransition() else null
            val drift = transition?.animateFloat(0f, 1f, infiniteRepeatable(tween(2800), RepeatMode.Reverse))
            val lift = transition?.animateFloat(0f, 1f, infiniteRepeatable(tween(1500), RepeatMode.Reverse))
            Image(painterResource(Res.drawable.duet_boat), null, Modifier.matchParentSize().graphicsLayer {
                translationY = -1.8.dp.toPx() * (drift?.value ?: 0f)
                rotationZ = -1.2f * (drift?.value ?: 0f)
            }, contentScale = ContentScale.FillBounds)
            Image(painterResource(Res.drawable.duet_heart), null, Modifier.matchParentSize().graphicsLayer {
                translationY = -5.dp.toPx() * (lift?.value ?: 0f)
            }, contentScale = ContentScale.FillBounds)
            Row(Modifier.fillMaxWidth().padding(start = if (tab) 20.dp else 5.dp, end = 10.dp, top = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (!tab) NavigationBackButton(back)
                Text("Duets", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineMedium,
                    fontSize = QS.lakeTitle, fontWeight = FontWeight.Bold, letterSpacing = QS.tracking)
                IconButton({ navigate(QuestionPage.HISTORY, null) }) { Icon(Icons.Outlined.History, "Our letters", Modifier.size(22.dp)) }
                IconButton({ navigate(QuestionPage.SEARCH, null) }) { Icon(Icons.Outlined.Search, "Find a prompt", Modifier.size(22.dp)) }
            }
        }
    }
}

@Composable internal fun Caption(value: String) {
    val color = if (Q.paper.luminance() < .5f) QS.emberLight else QS.ember
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizontalDivider(Modifier.width(18.dp), color = color.copy(alpha = .45f))
        Text(value.uppercase(), color = color, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
        HorizontalDivider(Modifier.width(18.dp), color = color.copy(alpha = .45f))
    }
}

@Composable internal fun CurrentDuet(state: SparkState, session: SparkSession, onOpen: (String) -> Unit, options: () -> Unit) {
    if (session.state == "skipped") {
        Caption("Today")
        Text("Taking a breather", style = MaterialTheme.typography.headlineMedium)
        Text("Choose a mood below or come back tomorrow.", color = Q.muted, textAlign = TextAlign.Center)
        return
    }
    val member = state.home?.members?.firstOrNull { it.id != state.account }
    val partner = member?.let { partnerDisplayName(it.id, it.name, session.couple) } ?: "Your partner"
    val me = session.submitted(state.account)
    val them = session.submittedBy.any { it != state.account }
    Caption((if (state.daily?.carried == true) "Still open" else "Today") + " · " + session.deck)
    Text(state.home?.promptText(session) ?: session.question, Modifier.widthIn(max = 290.dp), textAlign = TextAlign.Center,
        style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
        fontSize = if (LocalDensity.current.fontScale > 1.3f) QS.compactPrompt else QS.prompt, lineHeight = QS.leading)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        if (them && member != null) MemberAvatar(member, 23)
        else Icon(Icons.Outlined.Lock, null, Modifier.size(15.dp), tint = Q.muted)
        Text(when {
            session.revealed -> "Both letters are open"
            me -> "Your reply is sealed"
            them -> "$partner left you a sealed reply"
            else -> "Only you two · Open together"
        }, style = MaterialTheme.typography.bodyMedium, color = Q.muted)
    }
    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
        Button({ onOpen(session.id) }, Modifier.widthIn(min = 198.dp).heightIn(min = 46.dp).weight(1f, false),
            shape = Q.pill, colors = ButtonDefaults.buttonColors(containerColor = Q.ink, contentColor = Q.paper)) {
            Icon(if (session.revealed) Icons.Outlined.FavoriteBorder else Icons.Outlined.MailOutline, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(when {
                session.revealed -> "Read both replies"
                me -> "View my reply"
                them -> "Answer to reveal"
                state.home?.decks?.flatMap { it.questions }?.find { it.id == session.questionId }?.choices?.isNotEmpty() == true -> "Make your pick"
                else -> "Go first"
            }, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        }
        if (session.open) FilledIconButton(options, colors = IconButtonDefaults.filledIconButtonColors(containerColor = Q.warm, contentColor = Q.ink)) {
            Icon(Icons.Outlined.MoreHoriz, "Duet options")
        }
    }
}

@Composable internal fun Moods(home: SparkHome, compact: Boolean, navigate: (QuestionPage, String?) -> Unit) {
    val public = home.decks.filter { it.id != INTIMACY && it.questions.isNotEmpty() }
    val extras = if (home.intimacy != null) listOf(INTIMACY to "Intimacy") else emptyList()
    val items = public.map { it.id to it.name } + extras
    if (items.isEmpty()) return
    val scale = LocalDensity.current.fontScale
    val columns = if (scale > 1.25f) 2 else 3
    Column(Modifier.fillMaxWidth().padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.Center, itemVerticalAlignment = Alignment.CenterVertically) {
            Text("Pick a mood", style = MaterialTheme.typography.titleLarge, fontSize = QS.moodTitle)
            if (public.isNotEmpty()) TextButton({
                val questions = public.flatMap { it.questions }.filterNot { it.id == home.active?.questionId }
                navigate(QuestionPage.PREVIEW, (questions.randomOrNull() ?: public.first().questions.first()).id)
            }, contentPadding = PaddingValues(4.dp)) {
                Icon(Icons.Outlined.Shuffle, null, Modifier.size(16.dp), tint = Q.muted)
                Text(" Surprise me", style = MaterialTheme.typography.bodyMedium, color = Q.muted)
            }
        }
        val size = if (compact) 65 else 76
        items.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { (key, label) ->
                    val locked = key == INTIMACY && home.intimacy?.available != true
                    Surface(onClick = { navigate(if (locked) QuestionPage.INTIMACY else QuestionPage.TOPIC, key) },
                        modifier = Modifier.weight(1f), shape = QS.row, color = Q.paper) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            MoodArt(key, size)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (locked) Icon(Icons.Outlined.Lock, null, Modifier.size(14.dp).padding(end = 2.dp))
                                Text(label, style = MaterialTheme.typography.titleMedium, fontSize = QS.moodLabel, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
