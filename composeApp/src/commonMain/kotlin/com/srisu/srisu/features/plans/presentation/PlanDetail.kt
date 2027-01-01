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
import androidx.compose.ui.platform.LocalDensity

@Composable internal fun CompareDates(plan:Plan, state:PlanState) {
    val other=plan.change ?: return
    val t=MaterialTheme.typography
    val c=MaterialTheme.colorScheme
    val partner=state.partnerLabel()
    @Composable fun option(next:Boolean,mod:Modifier) {
        val dt=(if(next)other.startsAt else plan.startsAt).localDateTime()
        Column(mod,verticalArrangement=Arrangement.spacedBy(3.dp)) {
            Text(if(next) (if(other.author==state.account)"You" else partner)+" suggested"
                else if(plan.response=="yes")"Still agreed" else "First invitation",style=t.bodySmall,color=c.onSurfaceVariant)
            Text(dt.date.shortDate(),style=t.titleMedium)
            Text(dt.time.clockTime(),style=t.titleLarge,color=if(next)Style.accent(c) else c.onSurface)
            if(other.title!=plan.title) Text(if(next)other.title else plan.title,style=t.titleMedium)
            if(other.place!=plan.place) Text((if(next)other.place else plan.place).ifBlank {"No place set"})
            if(other.artwork.isNotEmpty() && other.artwork!=plan.artwork) {
                val scene=if(next)dateScene(other.artwork,other.title) else dateScene(plan.artwork,plan.title)
                Image(painterResource(scene.image),scene.key.cap(),Modifier.fillMaxWidth().clip(Style.tile))
            }
        }
    }
    PlanSurface {
        if(LocalDensity.current.fontScale>1.35f) {
            option(false,Modifier.fillMaxWidth())
            option(true,Modifier.fillMaxWidth())
        } else Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            option(false,Modifier.weight(1f))
            option(true,Modifier.weight(1f))
        }
        Text(if(plan.response=="yes")"The original time stays until you both agree." else "Neither time is confirmed yet.",
            style=t.bodySmall,color=c.onSurfaceVariant)
    }
}

@Composable internal fun PlanActions(state:PlanState, act:(String)->Unit, edit:()->Unit, chat:()->Unit,
    calendar:()->Unit, moment:(Long)->Unit, repeat:()->Unit, retry:()->Unit) {
    val plan=state.plan ?: return
    val user=state.account
    PlanBar {
        @Composable fun action(label:String,click:()->Unit,main:Boolean=true,icon:ImageVector?=null) {
            PlanPill(label,click,Modifier.weight(if(main)1.3f else 1f),icon,main,state.canAct)
        }
        when {
            state.cardError!=null -> action("Retry chat invite",retry)
            plan.state=="completed" -> {
                action("Undo done",{act("undo_complete")},false)
                action("Share a Moment",{moment(plan.couple)},icon=Icons.Outlined.CameraAlt)
            }
            plan.ended -> action("Plan another date",repeat)
            plan.allows("decline",user) -> {
                if(plan.change==null) action("Another time",edit,false)
                else action(if(plan.response=="yes")"Keep original" else "Decline",{act("decline")},false)
                if(plan.allows("accept",user)) action(if(plan.change==null)"I’m in" else "Accept change",{act("accept")},icon=Icons.Outlined.Check)
            }
            plan.allows("complete",user) -> action("We went",{act("complete")},icon=Icons.Outlined.FavoriteBorder)
            plan.change!=null -> action("Withdraw change",{act("withdraw_change")})
            else -> {
                action("Chat",chat,false,Icons.Outlined.ChatBubbleOutline)
                if(plan.response=="yes") action("Add to calendar",calendar,icon=Icons.Outlined.CalendarMonth)
                else action("Edit invitation",edit)
            }
        }
    }
}

internal val reminderTimes=listOf(null to "Off",15 to "15 min",60 to "1 hour",1440 to "1 day")

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun ReminderSheet(plan:Plan,selected:Int?,state:ReminderState,choose:(Int?)->Unit,close:()->Unit) {
    ModalBottomSheet(onDismissRequest=close) {
        Column(Modifier.padding(horizontal=20.dp).padding(bottom=18.dp)) {
            Text("Remind me",style=MaterialTheme.typography.titleLarge)
            Text("Only on this phone. Changes update when SriSu syncs.",style=MaterialTheme.typography.bodyMedium)
            reminderTimes.forEach { (minutes,name) ->
                val past=minutes!=null && plan.instant.toEpochMilliseconds()-minutes*60_000L<=Clock.System.now().toEpochMilliseconds()
                Row(Modifier.fillMaxWidth().clickable(enabled=!past) {choose(minutes);close()}.heightIn(min=52.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    RadioButton(selected==minutes,null,enabled=!past)
                    Text(name+(if(minutes!=null)" before" else "")+if(past)" · Time passed" else "",Modifier.padding(start=10.dp))
                }
            }
            state.error?.let {Text(it,color=MaterialTheme.colorScheme.error)}
        }
    }
}
