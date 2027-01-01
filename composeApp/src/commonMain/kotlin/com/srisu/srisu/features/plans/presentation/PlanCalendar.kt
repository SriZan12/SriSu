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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate

internal data class CalendarEntry(val plan: Plan, val invite: Boolean)
internal fun calendarDays(plans: List<Plan>): Map<LocalDate, List<CalendarEntry>> = buildList {
    plans.filterNot { it.state=="cancelled" || it.state=="declined" }.forEach { p ->
        val original=p.startsAt.localDateTime().date
        val proposed=p.change?.startsAt?.localDateTime()?.date
        add(original to CalendarEntry(p,p.response!="yes" || original==proposed))
        if(proposed!=null && original!=proposed) add(proposed to CalendarEntry(p,true))
    }
}.groupBy({it.first},{it.second})

@Composable internal fun CircleADay(selected:LocalDate, days: Map<LocalDate,List<CalendarEntry>>, select:(LocalDate)->Unit) {
    val c=MaterialTheme.colorScheme
    val t=MaterialTheme.typography
    val first=LocalDate(selected.year,selected.month,1)
    val count=first.daysUntil(first.plus(1,DateTimeUnit.MONTH))
    val offset=first.dayOfWeek.ordinal.plus(1)%7
    Column(Modifier.fillMaxWidth().clip(Style.ticket).background(c.surfaceContainer)) {
        val large=androidx.compose.ui.platform.LocalDensity.current.fontScale>1.15f
        Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.BottomStart) {
            Image(painterResource(Res.drawable.plan_month),null,Modifier.fillMaxWidth().padding(bottom=if(large)72.dp else 0.dp).aspectRatio(350f/110),contentScale=ContentScale.Crop)
            Row(Modifier.padding(12.dp).clip(CircleShape).background(Style.tag),verticalAlignment=Alignment.CenterVertically) {
                IconButton({select(first.minus(1,DateTimeUnit.MONTH))}) {Icon(Icons.Outlined.ChevronLeft,"Previous month",tint=Style.ink)}
                Text("${first.month.name.cap()} ${first.year}",style=t.titleMedium,color=Style.ink,modifier=Modifier.weight(1f,fill=false))
                IconButton({select(first.plus(1,DateTimeUnit.MONTH))}) {Icon(Icons.Outlined.ChevronRight,"Next month",tint=Style.ink)}
            }
        }
        Column(Modifier.padding(horizontal=6.dp,vertical=9.dp)) {
            Row { "SMTWTFS".forEach { label ->
                Box(Modifier.weight(1f).heightIn(min=22.dp),contentAlignment=Alignment.Center) {
                    Text(label.toString(),style=t.bodySmall,color=c.onSurfaceVariant)
                }
            } }
            repeat((count+offset+6)/7) { row ->
                Row {
                    repeat(7) { column ->
                        val index=row*7+column-offset
                        if(index !in 0 until count) Spacer(Modifier.weight(1f))
                        else {
                            val day=first.plus(index,DateTimeUnit.DAY)
                            val entries=days[day].orEmpty()
                            val invite=entries.any {it.invite}
                            val active=day==selected
                            Box(Modifier.weight(1f).heightIn(min=44.dp).semantics {
                                contentDescription=day.shortDate()+when {
                                    invite -> ", invitation"
                                    entries.isNotEmpty() -> ", planned"
                                    else -> ""
                                }
                                this.selected=active
                            }.clickable {select(day)},contentAlignment=Alignment.Center) {
                                Canvas(Modifier.matchParentSize()) {
                                    val r=minOf(size.minDimension*.39f,17.dp.toPx())
                                    if(active) drawCircle(c.primary,r)
                                    else if(entries.isNotEmpty()) rotate(-26f) {
                                        drawOval(Style.accent(c),center-Offset(r,r*.88f), Size(2*r,1.76f*r),style=Stroke(1.6.dp.toPx()))
                                    }
                                    if(invite) drawCircle(Style.accent(c),2.5.dp.toPx(),center+Offset(0f,r+1.dp.toPx()))
                                }
                                Text(day.day.toString(),style=t.titleSmall,color=if(active)c.onPrimary else c.onSurface)
                            }
                        }
                    }
                }
            }
        }
    }
}
