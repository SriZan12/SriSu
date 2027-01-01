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
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.painterResource
import srisu.composeapp.generated.resources.*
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
    TogetherGallery(members, user, couple.id, covers, home::image, create, onReply, onChat, onOpen, home::reactToCover)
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
    react: suspend (Moment)->Boolean = { false },
) {
    val colors = MaterialTheme.colorScheme
    val peer = members.indexOfFirst { it.id != user }
    val mine = members.indexOfFirst { it.id == user }
    if (peer < 0 || mine < 0) return
    val name = partnerDisplayName(members[peer].id, members[peer].name.ifBlank { "Your partner" }, coupleId)
    val reply = covers[peer]?.takeIf { it.canReply }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val scale = LocalDensity.current.fontScale
        val minPanel = 95.dp + 60.dp * scale
        val minHeight = minPanel * 2 + 20.dp
        val height = (maxHeight - 65.dp).coerceAtLeast(minHeight)
        val density = LocalDensity.current
        val pixels = with(density) { height.toPx() }
        val limit = maxOf(.23f, minPanel / height)
        var ratio by rememberSaveable(coupleId) { mutableFloatStateOf(.5f) }
        var dragging by remember { mutableStateOf(false) }
        val smooth by animateFloatAsState(ratio.coerceIn(limit,1-limit),
            spring(dampingRatio=.88f,stiffness=420f),label="Photo divider")
        val fraction = if (dragging) ratio else smooth
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().height(height).clip(ExploreTokens.coverShape).background(ExploreTokens.seal)) {
                fun open(index: Int) {
                    when {
                        members[index].activeCount > 0 -> onOpen(members[index].id, covers[index]?.id)
                        index == mine -> create()
                        else -> onChat()
                    }
                }
                MomentHalf(members[peer],name,covers[peer],image,true,{open(peer)},
                    Modifier.align(Alignment.TopCenter).height(height * fraction + 16.dp))
                MomentHalf(members[mine],"You",covers[mine],image,false,{open(mine)},
                    Modifier.align(Alignment.BottomCenter).height(height * (1-fraction) + 16.dp))
                val drag = rememberDraggableState { delta ->
                    ratio = (ratio + delta / pixels).coerceIn(limit,1-limit)
                }
                HeartSeal(Modifier.align(Alignment.TopStart)
                    .offset(x=(this@BoxWithConstraints.maxWidth*.78f-32.dp).coerceAtLeast(0.dp),y=height*fraction-41.dp)
                    .size(64.dp).testTag("two-sides-divider")
                    .draggable(drag,Orientation.Vertical,onDragStarted={ratio=fraction;dragging=true},
                        onDragStopped={dragging=false})
                    .clickable(role=Role.Button) { ratio = if (fraction >= .5f) .34f else .66f }
                    .semantics {
                        contentDescription="Resize photos"
                        stateDescription=when {
                            fraction > .51f -> "$name has the larger photo"
                            fraction < .49f -> "Your photo is larger"
                            else -> "Photos are balanced"
                        }
                    })
            }
            var error by remember(reply?.id) { mutableStateOf(false) }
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
                if (reply != null) key(reply.id) {
                    var liked by remember(reply.reacted) { mutableStateOf(reply.reacted) }
                    var busy by remember { mutableStateOf(false) }
                    val scope = rememberCoroutineScope()
                    IconToggleButton(checked=liked,enabled=!busy,onCheckedChange={ desired ->
                        busy=true
                        error=false
                        scope.launch {
                            try {
                                if (react(reply.copy(reacted=liked))) liked=desired else error=true
                            } finally { busy=false }
                        }
                    }, modifier=Modifier.size(48.dp).background(colors.surfaceContainer,CircleShape)) {
                        if (busy) CircularProgressIndicator(Modifier.size(16.dp),strokeWidth=2.dp)
                        else Icon(if(liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            if(liked) "Remove heart" else "Send a heart",Modifier.size(22.dp),
                            tint=if(liked) ExploreTokens.flame else colors.onSurface)
                    }
                }
                FilledIconButton(onClick=create,modifier=Modifier.size(48.dp),
                    colors=IconButtonDefaults.filledIconButtonColors(containerColor=colors.surfaceContainer,contentColor=colors.onSurface)) {
                    Icon(Icons.Outlined.PhotoCamera,"Add a photo or video", Modifier.size(22.dp))
                }
            }
            if(error) Text("Couldn’t update your heart. Tap it to retry.",color=colors.error,style=MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable private fun HeartSeal(modifier:Modifier) {
    Box(modifier,contentAlignment=Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val r=size.minDimension/2
            fun point(i:Int,radius:Float):Offset {
                val angle=i*kotlin.math.PI/10
                return center+Offset(cos(angle).toFloat(),sin(angle).toFloat())*radius
            }
            repeat(20) { drawCircle(ExploreTokens.seal,r*.17f,point(it,r*.83f)) }
            drawCircle(ExploreTokens.seal,r*.87f)
            drawCircle(ExploreTokens.flame.copy(.7f),r*.78f,style=Stroke(1.dp.toPx(),
                pathEffect=PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(),3.dp.toPx()))))
            repeat(10) { drawLine(ExploreTokens.flame.copy(.65f),point(it*2,r*.49f),point(it*2,r*.59f),1.dp.toPx()) }
        }
        Icon(Icons.Filled.Favorite,null,Modifier.size(27.dp),tint=ExploreTokens.flame)
    }
}

private class DividerEdge(val upper: Boolean) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val wave = with(density) { 32.dp.toPx() }
        val gap = with(density) { 3.dp.toPx() }
        val w = size.width
        val h = size.height
        val left = if (upper) h-gap/2 else wave+gap/2
        val right = if (upper) h-wave-gap/2 else gap/2
        return Outline.Generic(Path().apply {
            moveTo(0f,left)
            lineTo(w,right)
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
    val gradient=listOf(if(upper) shade.copy(.55f) else colors.transparent,colors.transparent,shade.copy(.7f))
    Box(modifier.fillMaxWidth().clip(remember(upper){DividerEdge(upper)})
        .background(if(active) colors.mediaBackground else if(upper) colors.surfaceContainerHigh else colors.surfaceContainer)
        .testTag(if(upper) "partner-cover" else "own-cover")
        .clickable(role=Role.Button,onClickLabel=when {active->"Open Moment";upper->"Open chat";else->"Add a Moment"},onClick=open)) {
        if(photo!=null) {
            GuardedMomentImage(photo.feedUrl ?: photo.image,image,null,Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(gradient)))
        }
        if(photo!=null && moment.caption.isNotBlank()) Text(moment.caption,
            Modifier.align(Alignment.BottomStart).padding(start=16.dp,end=if(upper) 105.dp else 16.dp,
                bottom=if(upper) 30.dp else 48.dp+23.dp*LocalDensity.current.fontScale),
            style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold,color=ink,
            maxLines=2,overflow=TextOverflow.Ellipsis)
        if(!active) {
            Column(Modifier.align(Alignment.Center).padding(horizontal=18.dp),horizontalAlignment=Alignment.CenterHorizontally,
                verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Image(painterResource(if(upper) Res.drawable.between_stamp else Res.drawable.postcard_art),null,Modifier.size(66.dp,48.dp))
                Text(if(upper) "Quiet on $name’s side" else "Add your side",style=MaterialTheme.typography.titleSmall,
                    maxLines=1,overflow=TextOverflow.Ellipsis)
                Text(if(upper) "Say hello in chat" else "Photo or video",style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
            }
            return@Box
        }
        if(moment!=null && photo==null) Text(moment.caption,Modifier.align(Alignment.Center).padding(horizontal=24.dp).padding(top=if(upper) 32.dp else 0.dp,bottom=if(upper) 0.dp else 32.dp),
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
                    moment==null -> "View Moments"
                    else -> listOfNotNull(minutesBetween(moment.publishedAt,moment.serverTime)?.let { ageLabel(it) }, if(person.activeCount>1) "+${person.activeCount-1}" else null).joinToString(" · ")
                },color=ink,style=MaterialTheme.typography.bodySmall,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            if(photo?.video!=null) Icon(Icons.Outlined.PlayArrow,"Video",Modifier.size(19.dp),tint=ink)
            if(moment!=null) {
                val public=moment.visibility=="public"
                val label=if(public) "Public" else "Just us"
                Row(Modifier.background(colors.mediaBackground.copy(.52f),MaterialTheme.shapes.pill).padding(9.dp,5.dp),
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                Icon(if(public) Icons.Outlined.Public else Icons.Outlined.Lock,label,Modifier.size(15.dp),tint=ink)
                if(LocalDensity.current.fontScale<=1.4f) Text(label,style=MaterialTheme.typography.labelMedium,color=ink)
                }
            }
        }
    }
}
