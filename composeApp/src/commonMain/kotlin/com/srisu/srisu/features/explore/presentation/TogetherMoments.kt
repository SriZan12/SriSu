package com.srisu.srisu.features.explore.presentation

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import com.srisu.srisu.core.identity.partnerDisplayName
import com.srisu.srisu.features.moments.data.*
import com.srisu.srisu.features.moments.presentation.*
import com.srisu.srisu.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Instant
import kotlin.time.TimeSource

@Composable internal fun TogetherMoments(
    couple: MomentCouple, user: Long, home: HomeMomentsViewModel, create: () -> Unit,
    onReply: (Long) -> Unit, onChat: () -> Unit, onOpen: (Long, Long?) -> Unit,
) {
    var visible by remember { mutableStateOf(false) }
    MomentLifecycle { visible = it }
    if (!visible) return
    val members = couple.members.sortedBy { it.id != user }
    if (members.size != 2 || members.none { it.id == user }) {
        MomentError("Couldn’t load both profiles.", home::refresh)
        return
    }
    val covers = members.map { person ->
        key(couple.id, person) { rememberCover(home, couple.id, person) }
    }
    TogetherGallery(members, user, couple.id, covers, home::image, create, onReply, onChat, onOpen)
}

// Read the same first unseen entry as the viewer. Only the viewer may record a view.
@OptIn(kotlin.time.ExperimentalTime::class)
@Composable private fun rememberCover(home: HomeMomentsViewModel, couple: Long, person: MomentPerson): Moment? {
    if (person.activeCount == 0) return null
    val cover by produceState<Moment?>(null, home, couple, person) {
        while (true) {
            val start = TimeSource.Monotonic.markNow()
            val item = if (value == null) home.cover(couple, person.id) else withTimeoutOrNull(5_000) { home.cover(couple, person.id) }
            val remaining = item?.let {
                runCatching { (Instant.parse(it.expiresAt) - Instant.parse(it.serverTime)).inWholeMilliseconds -
                    start.elapsedNow().inWholeMilliseconds }.getOrDefault(0L)
            } ?: 0L
            value = item?.takeIf { remaining > 0 }
            if (remaining in 1..30_000) {
                delay(remaining)
                value = null
                home.refresh()
                break
            }
            // Refresh before the lease expires. Revoke the old image if revalidation stalls.
            delay(if (value == null) 30_000 else 25_000)
        }
    }
    return cover
}

@Composable internal fun TogetherGallery(
    members: List<MomentPerson>, user: Long, coupleId: Long, covers: List<Moment?>,
    image: suspend (String) -> ByteArray?, create: () -> Unit,
    onReply: (Long) -> Unit, onChat: () -> Unit, onOpen: (Long, Long?) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val peer = members.indexOfFirst { it.id != user }
    val mine = members.indexOfFirst { it.id == user }
    if (peer < 0 || mine < 0) return
    val name = partnerDisplayName(members[peer].id, members[peer].name.ifBlank { "Your partner" }, coupleId)
    val reply = covers[peer]?.takeIf { it.canReply }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val scale = LocalDensity.current.fontScale
        val minPanel = 86.dp + 31.dp * scale
        val height = (maxHeight - 65.dp).coerceAtLeast(minPanel * 2 + 20.dp)
        val density = LocalDensity.current
        val pixels = with(density) { height.toPx() }
        val limit = maxOf(.23f, minPanel / height)
        var ratio by rememberSaveable(coupleId) { mutableFloatStateOf(.61f) }
        var dragging by remember { mutableStateOf(false) }
        val smooth by animateFloatAsState(ratio.coerceIn(limit,1-limit),
            spring(dampingRatio=.88f,stiffness=420f),label="Photo divider")
        val fraction = if (dragging) ratio else smooth
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().height(height).clip(MaterialTheme.shapes.large).background(colors.background)) {
                fun open(index: Int) {
                    when {
                        members[index].activeCount > 0 -> onOpen(members[index].id, covers[index]?.id)
                        index == mine -> create()
                        else -> onChat()
                    }
                }
                // Keep the two curves parallel even when one side is much taller.
                MomentHalf(members[peer],name,covers[peer],image,true,{open(peer)},
                    Modifier.align(Alignment.TopCenter).height(height * fraction + 20.dp))
                MomentHalf(members[mine],"You",covers[mine],image,false,{open(mine)},
                    Modifier.align(Alignment.BottomCenter).height(height * (1-fraction) + 20.dp))
                val drag = rememberDraggableState { delta ->
                    ratio = (ratio + delta / pixels).coerceIn(limit,1-limit)
                }
                Surface(onClick={ ratio = if (fraction > .5f) .34f else .66f },
                    modifier=Modifier.align(Alignment.TopCenter).offset(y=height*fraction-25.dp)
                        .size(50.dp).testTag("two-sides-divider")
                        .draggable(drag,Orientation.Vertical,onDragStarted={ratio=fraction;dragging=true},
                            onDragStopped={dragging=false})
                        .semantics {
                            contentDescription="Resize photos"
                            stateDescription=if (fraction > .5f) "$name has the larger photo" else "Your photo is larger"
                        },shape=CircleShape,color=colors.background,shadowElevation=3.dp) {
                    Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                        Icon(Icons.Outlined.KeyboardArrowUp,null,Modifier.size(14.dp))
                        Icon(Icons.Filled.Favorite,null,Modifier.size(19.dp),tint=HomeSpace.orange)
                        Icon(Icons.Outlined.KeyboardArrowDown,null,Modifier.size(14.dp))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top=10.dp),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Surface(onClick={ if(reply != null) onReply(reply.id) else onChat() },modifier=Modifier.weight(1f),
                    shape=MaterialTheme.shapes.pill,color=colors.surfaceContainer) {
                    Row(Modifier.heightIn(min=48.dp).padding(horizontal=16.dp),
                        horizontalArrangement=Arrangement.spacedBy(9.dp),verticalAlignment=Alignment.CenterVertically) {
                        Icon(Icons.Outlined.ChatBubbleOutline,null,Modifier.size(18.dp),tint=colors.onSurfaceVariant)
                        Text(if(reply!=null) "Reply to $name…" else "Chat with $name",
                            style=MaterialTheme.typography.bodyMedium,color=colors.onSurfaceVariant,
                            maxLines=1,overflow=TextOverflow.Ellipsis)
                    }
                }
                FilledIconButton(onClick=create,modifier=Modifier.size(48.dp),
                    colors=IconButtonDefaults.filledIconButtonColors(containerColor=colors.onSurface,contentColor=colors.surface)) {
                    Icon(Icons.Outlined.PhotoCamera,"Add a photo or video", Modifier.size(22.dp))
                }
            }
        }
    }
}

private class DividerEdge(val upper: Boolean) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val wave = with(density) { 40.dp.toPx() }
        val gap = with(density) { 4.dp.toPx() }
        val w = size.width
        val h = size.height
        val left = if (upper) h-gap/2 else wave+gap/2
        val right = if (upper) h-wave-gap/2 else gap/2
        return Outline.Generic(Path().apply {
            moveTo(0f,left)
            cubicTo(.34f*w,left,.66f*w,right,w,right)
            lineTo(w,if(upper) 0f else h)
            lineTo(0f,if(upper) 0f else h)
            close()
        })
    }
}

@Composable private fun MomentHalf(
    person: MomentPerson, name: String, moment: Moment?, image: suspend (String)->ByteArray?,
    upper: Boolean, open: () -> Unit, modifier: Modifier,
) {
    val colors=MaterialTheme.colorScheme
    val active=person.activeCount>0
    val photo=moment?.photos?.firstOrNull()
    val ink=if(active) colors.onMedia else colors.onSurface
    val shade=colors.mediaBackground.copy(alpha=.79f)
    val gradient=if(upper) listOf(shade,colors.transparent) else listOf(colors.transparent,shade)
    Box(modifier.fillMaxWidth().clip(remember(upper){DividerEdge(upper)})
        .background(if(active) colors.mediaBackground else if(upper) colors.surfaceContainerHigh else colors.surfaceContainer)
        .testTag(if(upper) "partner-cover" else "own-cover")
        .clickable(role=Role.Button,onClickLabel=when {active->"Open Moment";upper->"Open chat";else->"Add a Moment"},onClick=open)) {
        if(photo!=null) {
            GuardedMomentImage(photo.image,image,null,Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(gradient)))
        }
        if(!active) Icon(if(upper) Icons.Outlined.ChatBubbleOutline else Icons.Outlined.AddAPhoto,
            null,Modifier.align(Alignment.Center).size(30.dp),tint=colors.onSurfaceVariant)
        else if(moment!=null && photo==null) Text(moment.caption,Modifier.align(Alignment.Center).padding(horizontal=24.dp),
            color=ink,maxLines=2,overflow=TextOverflow.Ellipsis)
        Row(Modifier.align(if(upper) Alignment.TopStart else Alignment.BottomStart)
            .fillMaxWidth().padding(14.dp),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            GuardedMomentImage(person.photoUrl,image,null,Modifier.size(36.dp)
                .border(2.dp,if(person.unseenCount>0) HomeSpace.orange else colors.onMedia,CircleShape)
                .clip(CircleShape),avatar=true)
            Column(Modifier.weight(1f)) {
                Text(name,style=MaterialTheme.typography.titleSmall,color=ink,maxLines=1,overflow=TextOverflow.Ellipsis)
                Text(when {
                    !active -> if(upper) "Say hello" else "Add yours"
                    moment==null -> "View Moments"
                    else -> listOfNotNull(momentTime(moment.publishedAt), if(person.activeCount>1) "+${person.activeCount-1}" else null).joinToString(" · ")
                },color=ink,style=MaterialTheme.typography.bodySmall,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            if(photo?.video!=null) Icon(Icons.Outlined.PlayArrow,"Video",Modifier.size(19.dp),tint=ink)
            if(moment!=null) {
                val public=moment.visibility=="public"
                val label=if(public) "Public" else "Just us"
                Icon(if(public) Icons.Outlined.Public else Icons.Outlined.Lock,label,Modifier.size(15.dp),tint=ink)
                if(LocalDensity.current.fontScale<=1.4f) Text(label,style=MaterialTheme.typography.labelMedium,color=ink)
            }
        }
    }
}
