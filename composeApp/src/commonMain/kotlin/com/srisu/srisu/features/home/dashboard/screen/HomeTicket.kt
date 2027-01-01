package com.srisu.srisu.features.home.dashboard.screen

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.srisu.srisu.features.home.dashboard.components.*
import com.srisu.srisu.features.home.dashboard.state.*
import com.srisu.srisu.features.plans.data.Plan
import com.srisu.srisu.theme.BetweenUs as B
import com.srisu.srisu.theme.HomeSpace as H
import kotlin.time.Clock
import kotlinx.coroutines.delay
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.painterResource
import srisu.composeapp.generated.resources.*

@Composable
internal fun PlanTicket(plan: Plan, c: HomeCoupleUi, load: HomeImageLoader, actions: HomeActions, reminder: (Long) -> Unit) {
    val zone = TimeZone.currentSystemDefault()
    val incoming = plan.allows("accept", c.account)
    val waiting = plan.state in listOf("invited", "change_proposed") && plan.proposedBy == c.account
    val date = plan.instant.toLocalDateTime(zone)
    var now by remember(plan.startsAt) { mutableStateOf(Clock.System.now()) }
    LaunchedEffect(plan.startsAt) {
        while (true) {
            delay(30_000)
            now = Clock.System.now()
        }
    }
    val days = now.toLocalDateTime(zone).date.daysUntil(date.date)
    val minutes = kotlin.math.ceil((plan.instant - now).inWholeMilliseconds / 60_000.0).toLong()
    val whenText = when {
        incoming && plan.change!=null -> "Change suggested"
        waiting && plan.change!=null -> "Change sent"
        incoming -> "${c.partner.name} invited you"
        waiting -> "Invitation sent"
        minutes in 1..59 -> "IN $minutes MIN"
        minutes in 60..180 && minutes % 60 == 0L -> "IN ${minutes/60}H"
        minutes in 60..180 -> "IN ${minutes/60}H ${minutes%60}M"
        days == 0 && plan.instant <= now -> "EARLIER TODAY"
        days == 0 -> "TODAY"
        days == 1 -> "TOMORROW"
        days in 2..6 -> "IN $days DAYS"
        else -> "NEXT DATE"
    }
    val day = when (days) {
        0 -> "Today"
        1 -> "Tomorrow"
        else -> "${date.month.name.take(3).lowercase().replaceFirstChar(Char::uppercase)} ${date.day}"
    }
    val time = "${(date.hour + 11)%12 + 1}:${date.minute.toString().padStart(2,'0')} ${if (date.hour < 12) "AM" else "PM"}"
    val paper = H.paper
    val teal = B.teal
    val large = LocalDensity.current.fontScale > 1.3f
    Column(Modifier.fillMaxWidth().clip(H.card).background(B.ticket)) {
        BoxWithConstraints(Modifier.fillMaxWidth().clickable { actions.onPlan(plan.id) }) {
            val art = (maxWidth * if (large) .27f else .46f).coerceAtMost(175.dp)
            if (plan.artwork.isNotBlank()) {
                val scene = com.srisu.srisu.features.plans.presentation.dateScene(plan.artwork, plan.title)
                Image(painterResource(scene.image), null, Modifier.align(Alignment.CenterEnd).width(art)
                    .height(106.dp).clip(MaterialTheme.shapes.medium), contentScale = ContentScale.Crop)
            } else Image(painterResource(Res.drawable.between_city), null, Modifier.align(Alignment.BottomEnd).width(art)
                .height(106.dp), contentScale = ContentScale.Fit, alignment = Alignment.BottomEnd)
            Column(Modifier.padding(start = 17.dp, end = art).heightIn(min = 106.dp).padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)) {
                Text(whenText, style = if (incoming || waiting) B.label else MaterialTheme.typography.labelSmall, color = teal)
                Text(plan.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("$day · $time", style = MaterialTheme.typography.bodyMedium)
                if (zone.id != plan.timeZone) Text("Your time · ${zone.id}", style = B.caption)
            }
        }
        Canvas(Modifier.fillMaxWidth().height(1.dp)) {
            drawLine(teal.copy(alpha = .5f), Offset.Zero, Offset(size.width, 0f), 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx())))
            drawCircle(paper, 10.dp.toPx(), Offset.Zero)
            drawCircle(paper, 10.dp.toPx(), Offset(size.width, 0f))
        }
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CoupleMini(c, load)
                Text(if (incoming) "Your turn" else if (waiting) "Sent" else "Both going", style = B.caption)
            }
            if (incoming || waiting) {
                TextButton({ actions.onPlan(plan.id) }, contentPadding = PaddingValues(0.dp)) {
                    Text(if (incoming) "Respond" else "View plan", style = B.label, color = teal)
                }
            } else {
                if (days == 0 && minutes > 0) IconButton({ reminder(plan.id) }, enabled = c.planFresh) {
                    Icon(Icons.Outlined.NotificationsNone, "Remind me", Modifier.size(18.dp), teal)
                }
                TextButton({
                    if (plan.cardEventId.isNotBlank()) actions.onChatMessage(plan.cardEventId) else actions.onDraft("nudge")
                }, contentPadding = PaddingValues(0.dp)) {
                    Text("Discuss ", style = B.label, color = teal)
                    Icon(painterResource(Res.drawable.between_chat), null, Modifier.size(15.dp), teal)
                }
            }
        }
    }
}

@Composable
internal fun Challenge(c: HomeCoupleUi, actions: HomeActions, retry: () -> Unit) {
    when (val section = c.challenge) {
        HomeSection.Loading -> HomeRowSkeleton(challenge = true)
        HomeSection.Failed -> RetryRow("Your challenge couldn’t refresh.", retry)
        else -> {
            val item = (section as? HomeSection.Ready)?.value
            val subtitle = when (item?.status) {
                null -> "Choose your first challenge"
                HomeChallengeStatus.COMPLETED -> "You both did it · Choose another"
                HomeChallengeStatus.PAUSED -> "Paused · Resume when you’re ready"
                HomeChallengeStatus.INVITED -> "An invitation to do this together"
                HomeChallengeStatus.ENDED -> "This challenge ended"
                HomeChallengeStatus.ONE_CONFIRMED -> if (item.members.any { it.confirmed && it.person.id == c.partner.id })
                    "${c.partner.name}’s done · Your turn" else "You did it · Waiting for your partner"
                else -> "At your own pace"
            }
            Row(Modifier.fillMaxWidth().clickable {
                actions.onChallenge(item?.takeUnless { it.status == HomeChallengeStatus.COMPLETED }?.id)
            }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(43.dp).background(B.note(1), B.flagShape), contentAlignment = Alignment.Center) {
                    Icon(painterResource(Res.drawable.between_flag), null, Modifier.size(21.dp), H.orange)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(item?.title ?: "A little experience, together", style = MaterialTheme.typography.titleMedium)
                    Text(subtitle, style = B.caption, color = H.muted)
                }
                Icon(Icons.Outlined.ChevronRight, null, Modifier.size(18.dp))
            }
        }
    }
}

@Composable
internal fun Story(c: HomeCoupleUi, actions: HomeActions) {
    HorizontalDivider(color = H.line)
    Spacer(Modifier.height(9.dp))
    SpaceSection("Our story so far", "Profile", actions.onCoupleProfile) {
        val large = LocalDensity.current.fontScale > 1.3f
        val values = listOf(c.daysTogether, c.questionsDone, c.plansDone)
        val labels = listOf("Days", "Duets", "Plans")
        val icons = listOf(Res.drawable.between_days, Res.drawable.between_questions, Res.drawable.between_plans)
        val compact = LocalDensity.current.fontScale > 1.1f
        @Composable fun tile(i: Int, modifier: Modifier) {
            val click = {
                when (i) {
                    0 -> actions.onCoupleProfile()
                    1 -> actions.onSpark()
                    else -> actions.onPlan(null)
                }
            }
            val tile = modifier.clip(B.tileShape).background(B.tile(i)).clickable(onClick = click)
                .padding(horizontal = if (compact) 7.dp else 12.dp, vertical = 13.dp)
            if (large) {
                Row(tile, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Image(painterResource(icons[i]), null, Modifier.size(36.dp))
                    Text(labels[i], Modifier.weight(1f), style = B.label, color = B.ink(i))
                    Text(values[i]?.toString() ?: "—", style = B.section, color = B.ink(i))
                }
            } else {
                Column(tile, horizontalAlignment = if (compact) Alignment.CenterHorizontally else Alignment.Start) {
                    Image(painterResource(icons[i]), null, Modifier.size(36.dp))
                    Spacer(Modifier.height(6.dp))
                    Text(values[i]?.toString() ?: "—", style = B.count, color = B.ink(i))
                    Text(labels[i], style = B.label, color = B.ink(i))
                }
            }
        }
        if (large) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(3) { tile(it, Modifier.fillMaxWidth()) }
        } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(3) { tile(it, Modifier.weight(1f)) }
        }
        Spacer(Modifier.height(10.dp))
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton({ actions.onCreateMoment(c.id) }, contentPadding = PaddingValues(0.dp)) {
                Icon(Icons.Outlined.Add, null, Modifier.size(17.dp))
                Text("Add Moment", style = B.label)
            }
            TextButton(actions.onPlanner, contentPadding = PaddingValues(0.dp)) {
                Icon(painterResource(Res.drawable.between_date), null, Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Plan a date", style = B.label)
            }
        }
    }
}
