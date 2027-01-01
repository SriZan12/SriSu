package com.srisu.srisu.features.plans.presentation

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.srisu.srisu.features.plans.data.*
import com.srisu.srisu.theme.PlanTicketStyle as Style
import kotlinx.datetime.*
import kotlin.time.Clock
import kotlin.time.Instant
import org.jetbrains.compose.resources.painterResource
import srisu.composeapp.generated.resources.*
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.style.TextOverflow
import com.srisu.srisu.core.identity.partnerDisplayName
import com.srisu.srisu.features.chat.matrix.ChatPartnerIdentity
import com.srisu.srisu.features.chat.matrix.presentation.PartnerAvatar
import org.jetbrains.compose.resources.DrawableResource

internal enum class DateScene(val key: String, val title: String, val time: LocalTime, val image: DrawableResource, val tile: DrawableResource) {
    Sunrise("sunrise", "Sunrise together", LocalTime(5,30), Res.drawable.plan_scene_0, Res.drawable.plan_tile_0),
    Movie("movie", "Movie night at home", LocalTime(20,0), Res.drawable.plan_scene_1, Res.drawable.plan_tile_1),
    Coffee("coffee", "Coffee for two", LocalTime(15,0), Res.drawable.plan_scene_2, Res.drawable.plan_tile_2),
    Walk("walk", "A walk by the lake", LocalTime(16,30), Res.drawable.plan_scene_3, Res.drawable.plan_tile_3),
    Dinner("dinner", "Dinner under the stars", LocalTime(19,30), Res.drawable.plan_scene_4, Res.drawable.plan_tile_4),
    Video("video", "A video date", LocalTime(20,0), Res.drawable.plan_scene_5, Res.drawable.plan_tile_5)
}

internal fun dateScene(key: String, title: String) = DateScene.entries.find { it.key == key }
    ?: DateScene.entries.find { title.contains(it.key, ignoreCase=true) } ?: DateScene.Sunrise

internal fun today() = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
internal fun String.localDateTime() = Instant.parse(this).toLocalDateTime(TimeZone.currentSystemDefault())
internal fun String.cap() = lowercase().replaceFirstChar(Char::uppercase)
internal fun LocalDate.shortDate() = "${dayOfWeek.name.take(3).cap()}, ${month.name.take(3).cap()} $day" +
    if (year != today().year) ", $year" else ""
internal fun LocalDate.relative() = when(this) {
    today() -> "Today"
    today().plus(1,DateTimeUnit.DAY) -> "Tomorrow"
    else -> shortDate()
}
internal fun LocalTime.clockTime() = "${(hour+11)%12+1}:${minute.toString().padStart(2,'0')} " + if (hour<12) "AM" else "PM"

@Composable internal fun PlanState.partnerLabel() = partner?.let { partnerDisplayName(it.id,it.name,home?.couple) } ?: "your partner"

@Composable internal fun PlanFace(member: PlanMember, couple: Long) {
    PartnerAvatar(ChatPartnerIdentity(partnerDisplayName(member.id,member.name,couple),member.photo,member.id),
        size=26.dp, initialsStyle=MaterialTheme.typography.labelSmall)
}

@Composable internal fun PlanTag(label: String, icon: ImageVector) {
    Row(Modifier.padding(12.dp).clip(CircleShape).background(Style.tag).padding(horizontal=10.dp,vertical=6.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
        Icon(icon,null,Modifier.size(15.dp),tint=Style.ink)
        Text(label, style=MaterialTheme.typography.bodySmall,fontWeight=FontWeight.Bold,color=Style.ink,maxLines=1,overflow=TextOverflow.Ellipsis)
    }
}

@Composable internal fun Ticket(plan: Plan, state: PlanState, onOpen: (() -> Unit)? = null, tag: String? = null) {
    val date = plan.startsAt.localDateTime()
    val scene = dateScene(plan.artwork,plan.title)
    val c = MaterialTheme.colorScheme
    val paper = Style.paper(c,scene.ordinal)
    val t = MaterialTheme.typography
    val who = state.partnerLabel()
    val label = when {
        !plan.ended && plan.response=="yes" && plan.state!="elapsed" -> "Both going"
        !plan.ended && plan.response!="yes" && plan.state!="elapsed" ->
            if(plan.proposedBy==state.account) "Waiting for $who" else "Your turn"
        else -> planStatus(plan)
    }
    Column(Modifier.fillMaxWidth().clip(Style.ticket).background(paper)
        .then(if(onOpen!=null) Modifier.clickable(onClick=onOpen) else Modifier)) {
        Box {
            Image(painterResource(scene.image),null,Modifier.fillMaxWidth().aspectRatio(360f/170),contentScale=ContentScale.Crop)
            PlanTag(tag ?: date.date.relative(), if(date.hour<17) Icons.Outlined.WbSunny else Icons.Outlined.NightsStay)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=13.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(15.dp)) {
            Column(Modifier.widthIn(min=44.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                Text(date.month.name.take(3),style=t.labelMedium,color=Style.accent(c),fontWeight=FontWeight.Bold)
                Text(date.day.toString(),style=t.headlineLarge)
            }
            VerticalDivider(Modifier.height(46.dp),color=c.onSurface.copy(alpha=.16f))
            Column(Modifier.weight(1f)) {
                Text(plan.title,style=t.titleLarge)
                Text("${date.dayOfWeek.name.cap()} · ${date.time.clockTime()}",style=t.bodyMedium,color=c.onSurfaceVariant)
            }
            if(onOpen!=null) Icon(Icons.Outlined.ChevronRight,null,Modifier.size(20.dp))
        }
        Canvas(Modifier.fillMaxWidth().height(1.dp)) {
            drawLine(c.onSurface.copy(alpha=.24f),Offset(14.dp.toPx(),0f),Offset(size.width-14.dp.toPx(),0f),
                1.dp.toPx(),pathEffect=PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(),2.dp.toPx())))
        }
        Box(Modifier.fillMaxWidth().height(0.dp)) {
            Canvas(Modifier.fillMaxWidth()) {
                drawCircle(c.surface,8.dp.toPx(),Offset.Zero)
                drawCircle(c.surface,8.dp.toPx(),Offset(size.width,0f))
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=13.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement=Arrangement.spacedBy((-5).dp)) {
                state.home?.members.orEmpty().forEach { PlanFace(it,plan.couple) }
            }
            Text(label,Modifier.weight(1f),style=t.labelMedium)
            when {
                plan.change!=null && onOpen!=null -> Icon(Icons.Outlined.SwapHoriz,"Change proposed",tint=Style.accent(c))
                plan.checklist.isEmpty() -> Icon(Icons.Outlined.FavoriteBorder,null,Modifier.size(17.dp))
                else -> {
                    Icon(Icons.Outlined.Check,null,Modifier.size(16.dp))
                    Text("${plan.checklist.count { it.checked }} of ${plan.checklist.size} ready",style=t.labelMedium,
                        modifier=Modifier.widthIn(max=120.dp))
                }
            }
        }
    }
}

@Composable internal fun PlanLine(title:String, subtitle:String?, onClick:()->Unit,
    scene:DateScene?=null, icon:ImageVector?=null, changed:Boolean=false) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clickable(onClick=onClick).heightIn(min=60.dp).padding(vertical=10.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        scene?.let { Image(painterResource(it.tile), null, Modifier.size(54.dp).clip(Style.tile)) }
        icon?.let { Icon(it,null,Modifier.size(20.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title,style=MaterialTheme.typography.titleMedium)
            if(!subtitle.isNullOrBlank()) Text(subtitle,style=MaterialTheme.typography.bodyMedium,color=c.onSurfaceVariant)
        }
        if(changed) Icon(Icons.Outlined.SwapHoriz,"Change proposed",tint=Style.accent(c),modifier=Modifier.size(19.dp))
        Icon(Icons.Outlined.ChevronRight,null,Modifier.size(18.dp),tint=c.onSurfaceVariant)
    }
}

@Composable internal fun AgendaRow(plan: Plan, tab:String, onOpen:(Long)->Unit) {
    val date = plan.startsAt.localDateTime()
    val suggested = plan.change?.startsAt?.localDateTime()
    val subtitle = when {
        tab=="past" -> "${date.date.shortDate()} · ${planStatus(plan)}"
        suggested!=null && tab!="upcoming" ->
            "${date.date.shortDate()} · ${date.time.clockTime()} → ${if(date.date!=suggested.date) suggested.date.shortDate() else ""} ${suggested.time.clockTime()}"
        else -> "${date.date.shortDate()} · ${date.time.clockTime()}"
    }
    PlanLine(plan.title,subtitle,{onOpen(plan.id)},dateScene(plan.artwork,plan.title),changed=plan.change!=null)
}
