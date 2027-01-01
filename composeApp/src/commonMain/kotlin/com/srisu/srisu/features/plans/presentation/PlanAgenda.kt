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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.platform.LocalDensity

@Composable internal fun PlanPill(label:String, action:()->Unit, modifier:Modifier=Modifier,
    icon:ImageVector?=null, primary:Boolean=true, enabled:Boolean=true) {
    val c=MaterialTheme.colorScheme
    Surface(onClick=action, modifier=modifier.heightIn(min=48.dp), enabled=enabled, shape=CircleShape,
        color=if(primary && enabled)c.primary else c.surfaceContainer,
        contentColor=if(!enabled)c.onSurfaceVariant else if(primary)c.onPrimary else c.onSurface) {
        Row(Modifier.padding(horizontal=12.dp,vertical=9.dp),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(7.dp,Alignment.CenterHorizontally)) {
            if(icon!=null) Icon(icon,null,Modifier.size(18.dp))
            Text(label,style=MaterialTheme.typography.labelMedium,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

@Composable internal fun PlanBar(content:@Composable RowScope.()->Unit) {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom+WindowInsetsSides.Horizontal)),
        horizontalAlignment=Alignment.CenterHorizontally) {
        HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant.copy(alpha=.4f))
        Row(Modifier.widthIn(max=596.dp).fillMaxWidth().padding(horizontal=18.dp,vertical=10.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp),content=content)
    }
}

@Composable private fun AgendaTabs(state:PlanState, browse:(String)->Unit) {
    val c=MaterialTheme.colorScheme
    val large=LocalDensity.current.fontScale>1.35f
    @Composable fun tab(key:String, title:String, modifier:Modifier) {
        val active=state.tab==key
        val count=state.home?.invitations ?: 0
        Row(modifier.heightIn(min=44.dp).clip(CircleShape).background(if(active)c.surface else c.surfaceContainer)
            .clickable(enabled=!state.busy && state.pending==null && !active){browse(key)}
            .semantics {selected=active; role=Role.Tab}.padding(vertical=6.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp,Alignment.CenterHorizontally)) {
            Text(title,style=MaterialTheme.typography.labelMedium,color=if(active)c.onSurface else c.onSurfaceVariant)
            if(key=="invitations" && count>0) Text(if(count>99)"99+" else count.toString(),
                Modifier.clip(CircleShape).background(Style.accent(c).copy(alpha=.12f)).padding(horizontal=6.dp,vertical=2.dp),
                style=MaterialTheme.typography.labelSmall,color=Style.accent(c))
        }
    }
    val tabs=listOf("upcoming" to "Upcoming","invitations" to "Invites","past" to "Past")
    val base=Modifier.fillMaxWidth().clip(Style.ticket).background(c.surfaceContainer).padding(4.dp)
    if(large) Column(base) { tabs.forEach {tab(it.first,it.second,Modifier.fillMaxWidth())} }
    else Row(base) { tabs.forEach {tab(it.first,it.second,Modifier.weight(1f))} }
}

internal fun LazyListScope.agenda(state:PlanState, browse:(String)->Unit, open:(Long)->Unit, more:()->Unit,
    resume:()->Unit, select:(LocalDate)->Unit, create:(LocalDate)->Unit,
    updateIdea:(String,DateIdea?)->Unit, convert:(String)->Unit) {
    val tab=state.tab
    val rows=state.page.items
    if(tab!="calendar" && tab!="ideas") item("tabs") { AgendaTabs(state,browse) }
    state.draft?.let { draft -> item("draft") {
        PlanLine("Continue draft",draft.title,resume,icon=Icons.Outlined.Edit)
    } }
    if(tab=="calendar") {
        val selected=state.selectedDay ?: today()
        val days=calendarDays(rows)
        item("month") {CircleADay(selected,days,select)}
        item("day") {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(selected.shortDate(), Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                TextButton({browse("invitations")}) {Text("Invites · ${state.home?.invitations ?: 0}",color=Style.accent(MaterialTheme.colorScheme))}
            }
        }
        val entries=days[selected].orEmpty()
        items(entries,key={it.plan.id}) { AgendaRow(it.plan,tab,open) }
        if(entries.isEmpty() && !state.busy && state.error==null) item { Text("No plans for this day.") }
        if(selected>=today()) item {TextButton({create(selected)},enabled=state.canAct) {
            Text("+  Plan for ${selected.relative()}",color=Style.accent(MaterialTheme.colorScheme))
        }}
        return
    }
    if(tab=="ideas") {
        item {Text("Find a day later. For now, see what you’d both like.",style=MaterialTheme.typography.bodyMedium)}
        items(state.sharedIdeas,key={it.id}) { idea ->
            val mutual=idea.interestedBy.size==2
            val mine=idea.creator==state.account
            val scene=dateScene(idea.preset,idea.title)
            Column(Modifier.clip(Style.ticket).background(Style.paper(MaterialTheme.colorScheme,scene.ordinal))) {
                Box {
                    Image(painterResource(scene.image),null,Modifier.fillMaxWidth().aspectRatio(360f/170))
                    PlanTag(when {mutual->"Both interested";mine->"Your idea";else->"${state.partnerLabel()} suggested"}, Icons.Outlined.FavoriteBorder)
                }
                Column(Modifier.padding(14.dp)) {
                    Text(idea.title,style=MaterialTheme.typography.titleLarge)
                    if(mutual) PlanPill("Choose a time",{convert(idea.id)},Modifier.fillMaxWidth().padding(top=8.dp),enabled=state.canAct)
                    TextButton({updateIdea(idea.preset,idea)},enabled=state.canAct) {
                        Text(when {mine->"Withdraw idea";mutual->"Undo interest";else->"Me too"})
                    }
                }
            }
        }
        if(state.sharedIdeas.none {it.creator==state.account}) item {
            Text("Suggest an idea",style=MaterialTheme.typography.titleMedium)
            listOf(DateScene.Coffee,DateScene.Walk,DateScene.Movie).filter { scene -> state.sharedIdeas.none {it.preset==scene.key} }.forEach {
                PlanLine(it.key.cap(),"Share with ${state.partnerLabel()}",{if(state.canAct)updateIdea(it.key,null)},scene=it)
            }
        }
        return
    }
    if(rows.isEmpty() && !state.busy && state.error==null) item("empty") {
        Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
            val art=when(tab) {"invitations"->DateScene.Walk;"past"->DateScene.Movie;else->DateScene.Coffee}
            Image(painterResource(art.image),null,Modifier.fillMaxWidth().aspectRatio(360f/170).clip(Style.ticket))
            Text(when(tab) {"invitations"->"No invitations waiting";"past"->"Your shared days will live here";else->"Your next plan starts with an idea"},style=MaterialTheme.typography.titleMedium)
            if(tab=="upcoming") Text("Pick a date or share an idea to find a time together.")
        }
    }
    if(tab=="past") {
        val done=rows.filter { it.state=="completed" }
        val elapsed=rows.filter { !it.ended && it.response=="yes" }
        val closed=rows.filter { it.state!="completed" && (it.ended || it.response!="yes") }
        if(elapsed.isNotEmpty()) item {Text("Did you go?",style=MaterialTheme.typography.titleMedium)}
        items(elapsed,key={it.id}) {AgendaRow(it,tab,open)}
        if(done.isNotEmpty()) {
            item {Text("Dates we made",style=MaterialTheme.typography.titleMedium)}
            item(done.first().id) {Ticket(done.first(),state,{open(done.first().id)})}
            items(done.drop(1),key={it.id}) {AgendaRow(it,tab,open)}
        }
        if(closed.isNotEmpty()) item {Text("Other plans",style=MaterialTheme.typography.titleMedium)}
        items(closed,key={it.id}) {AgendaRow(it,tab,open)}
    } else if(tab=="invitations") {
        for(incoming in listOf(true,false)) {
            val group=rows.filter { (it.proposedBy!=state.account)==incoming }
            if(group.isEmpty()) continue
            item {Text(if(incoming)"Your turn" else "Waiting for ${state.partnerLabel()}",style=MaterialTheme.typography.titleMedium)}
            items(group,key={it.id}) {AgendaRow(it,tab,open)}
        }
        if(state.sharedIdeas.isNotEmpty()) item {Text("Ideas",style=MaterialTheme.typography.titleMedium)}
        items(state.sharedIdeas,key={it.id}) {
            PlanLine(it.title,when {it.interestedBy.size==2->"Both interested";it.creator==state.account->"You suggested this"
                else->"${state.partnerLabel()} suggested this"},{browse("ideas")},scene=dateScene(it.preset,it.title))
        }
    } else {
        if(tab=="upcoming" && rows.isNotEmpty()) {
            item(rows.first().id) {Ticket(rows.first(),state,{open(rows.first().id)})}
            if(rows.size>1) item { Text("A little later",Modifier.padding(top=6.dp),style=MaterialTheme.typography.titleMedium) }
        }
        items(if(tab=="upcoming")rows.drop(1) else rows,key={it.id}) { plan ->
            Column {
                AgendaRow(plan,tab,open)
                if(plan.id!=rows.last().id) HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant.copy(alpha=.5f))
            }
        }
    }
    if(state.page.next!=null) item("more") {TextButton(onClick=more,enabled=!state.busy) {Text("More plans")}}
}
