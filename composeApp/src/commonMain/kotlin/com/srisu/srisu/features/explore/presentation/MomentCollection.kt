package com.srisu.srisu.features.explore.presentation

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.Send
import com.srisu.srisu.features.moments.presentation.ageLabel
import com.srisu.srisu.features.moments.presentation.minutesBetween
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.srisu.srisu.features.explore.data.*
import com.srisu.srisu.features.moments.data.MomentPreview
import com.srisu.srisu.theme.*
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant
import org.jetbrains.compose.resources.painterResource
import srisu.composeapp.generated.resources.*

internal data class JournalEntry(val card: ExploreCard, val moment: MomentPreview, val index: Int)

private fun instant(value: String?) = value?.let { runCatching { Instant.parse(it) }.getOrNull() }

internal fun momentTime(value: String?, zone: TimeZone = TimeZone.currentSystemDefault()): String? {
    val local = instant(value)?.toLocalDateTime(zone) ?: return null
    val hour = (local.hour + 11) % 12 + 1
    return "$hour:${local.minute.toString().padStart(2,'0')} ${if (local.hour < 12) "AM" else "PM"}"
}

// The service pages by couple. Order the authorized previews within the loaded set.
internal fun journalEntries(rows: List<ExploreCard>) = rows.flatMap { card ->
    card.visiblePreviews.mapIndexed { index, preview -> JournalEntry(card,preview,index) }
}.sortedByDescending { instant(it.moment.createdAt) }

@Composable internal fun PrivateStar(card: ExploreCard, status: FaveStatus?, dark: Boolean,
    enabled: Boolean, save: (Boolean) -> Unit) {
    FaveStar(card.couple.id,card.isFaved,status,dark,enabled,save)
}

@Composable internal fun FaveStar(id:Long, fallback:Boolean, status:FaveStatus?, dark:Boolean,
    enabled:Boolean, save:(Boolean)->Unit) {
    val saved = status?.confirmed ?: fallback
    val colors=MaterialTheme.colorScheme
    IconButton(onClick={save(!saved)},enabled=enabled && status?.pending!=true,
        modifier=Modifier.testTag("private-fave-$id").semantics {
            contentDescription=if(saved) "Remove couple from your private Faves" else "Save couple to your private Faves"
            if(status?.pending==true) stateDescription="Saving"
        }) {
        val ink=if(dark) colors.onMedia else colors.onSurface
        Box(Modifier.size(36.dp).background(if(dark) colors.mediaBackground.copy(.44f) else colors.transparent,CircleShape),
            contentAlignment=Alignment.Center) {
            if(status?.pending==true) CircularProgressIndicator(Modifier.size(18.dp),color=ink,strokeWidth=2.dp)
            else Icon(painterResource(if(saved) Res.drawable.discover_faved else Res.drawable.discover_fave),
                null,Modifier.size(21.dp),tint=if(saved && dark) ExploreTokens.star else if(saved) HomeSpace.orange else ink)
        }
    }
}

internal fun previewDescription(card: ExploreCard, index: Int, moment: MomentPreview): String =
    "Moment ${index+1} of ${maxOf(card.activeCount,card.visiblePreviews.size)} from ${card.couple.label}" +
        moment.caption.takeIf { it.isNotBlank() }?.let { ": ${it.take(120)}" }.orEmpty()

@Composable internal fun JournalMoment(
    entry: JournalEntry, enabled: Boolean, serverTime:String?, partner:String?, load: suspend (String) -> ByteArray?,
    open: ()->Unit, openAll: ()->Unit, profile: ()->Unit, share: ()->Unit, appreciate: ()->Unit, more: ()->Unit,
) {
    val (card, moment, index) = entry
    val colors = MaterialTheme.colorScheme
    val age = moment.createdAt?.let { minutesBetween(it,serverTime.orEmpty()) }?.let { ageLabel(it) }
        ?: momentTime(moment.createdAt)
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Column(Modifier.width(18.dp).fillMaxHeight().padding(top=20.dp)) {
            Box(Modifier.padding(start=0.dp).size(7.dp).background(
                if(card.hasUnopened) HomeSpace.orange else colors.outline,CircleShape))
            Canvas(Modifier.padding(start=3.dp,top=4.dp).width(1.dp).weight(1f)) {
                drawLine(colors.outlineVariant,androidx.compose.ui.geometry.Offset.Zero,
                    androidx.compose.ui.geometry.Offset(0f,size.height),strokeWidth=1.dp.toPx(),
                    pathEffect=androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(),4.dp.toPx())))
            }
        }
        Column(Modifier.weight(1f).padding(bottom=16.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom=6.dp),verticalAlignment=Alignment.CenterVertically) {
                Row(Modifier.weight(1f).heightIn(min=48.dp).clickable(enabled,role=Role.Button,
                    onClickLabel="Open couple profile",onClick=profile),verticalAlignment=Alignment.CenterVertically) {
                    CoupleAvatars(card.couple,load,Modifier.size(54.dp,32.dp))
                    Column(Modifier.padding(start=7.dp)) {
                        Text(card.couple.label,style=MaterialTheme.typography.titleSmall,fontWeight=FontWeight.Bold,maxLines=3,overflow=TextOverflow.Ellipsis)
                        Text(listOfNotNull(age,"Public")
                            .joinToString(" · "),style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
                    }
                }
                IconButton(onClick=more,enabled=enabled) { Icon(Icons.Outlined.MoreHoriz,"More couple actions") }
            }
            Box {
                ExplorePreview(moment,load,Modifier.fillMaxWidth().aspectRatio(1.68f).clip(ExploreTokens.roundPhoto)
                    .testTag("moment-${card.couple.id}-${moment.id}")
                    .semantics {contentDescription=previewDescription(card,index,moment)}
                    .clickable(enabled,role=Role.Button,onClickLabel="Open Moment",onClick=open),null)
                val extra=card.activeCount-card.visiblePreviews.size
                if (index==0 && extra>0) {
                    Box(Modifier.align(Alignment.TopStart).sizeIn(minWidth=48.dp,minHeight=48.dp)
                        .clickable(enabled,role=Role.Button,onClickLabel="View all Moments from ${card.couple.label}",onClick=openAll),
                        contentAlignment=Alignment.Center) {
                        Text("+$extra",Modifier.background(colors.mediaBackground.copy(alpha=.75f),MaterialTheme.shapes.pill)
                            .padding(9.dp,4.dp),style=MaterialTheme.typography.labelMedium,color=colors.onMedia)
                    }
                }
            }
            if (moment.caption.isNotBlank() && (moment.photos.isNotEmpty() || moment.posterUrl!=null)) {
                Text(moment.caption,Modifier.padding(top=9.dp),style=MaterialTheme.typography.bodyMedium,
                    maxLines=4,overflow=TextOverflow.Ellipsis)
            }
            FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                TextButton(share,enabled=enabled,modifier=Modifier.widthIn(max=175.dp),contentPadding=PaddingValues(0.dp)) {
                    Icon(Icons.AutoMirrored.Outlined.Send,null,Modifier.size(18.dp),tint=ExploreTokens.accent(colors))
                    Text(if (partner==null) "Connect to share" else "Show $partner",Modifier.padding(start=6.dp),color=ExploreTokens.accent(colors),
                        maxLines=2,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.labelLarge)
                }
                TextButton(appreciate,enabled=enabled,contentPadding=PaddingValues(0.dp)) {
                    Icon(Icons.Outlined.MailOutline,null,Modifier.size(18.dp),tint=colors.onSurface)
                    Text("Appreciate",Modifier.padding(start=6.dp),color=colors.onSurface,style=MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
