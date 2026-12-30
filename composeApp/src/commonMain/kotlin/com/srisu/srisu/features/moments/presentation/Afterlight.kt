package com.srisu.srisu.features.moments.presentation

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.*
import coil3.request.*
import coil3.size.Precision
import com.srisu.srisu.core.identity.partnerDisplayName
import com.srisu.srisu.features.moments.data.*
import com.srisu.srisu.theme.MomentPalette
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.drop
import org.jetbrains.compose.resources.stringResource
import srisu.composeapp.generated.resources.*
import kotlin.math.abs

// Null outside Discover, where there is no outer vertical pager.
internal val LocalDiscoverSelected = compositionLocalOf { true }
internal val LocalMomentPageMoving = compositionLocalOf<Boolean?> { null }

internal val momentGlide = tween<Float>(310, easing = CubicBezierEasing(.2f,.75f,.19f,1f))

// Sample a tiny, uncached version of the authorized pixels. Never decode a second full-size backdrop.
@Composable internal fun MomentWash(bytes: ByteArray?, opacity: () -> Float) {
    val context = LocalPlatformContext.current
    if (bytes == null) return
    val model = remember(bytes,context) {
        ImageRequest.Builder(context).data(bytes).size(8,12).precision(Precision.EXACT)
            .memoryCachePolicy(CachePolicy.DISABLED).diskCachePolicy(CachePolicy.DISABLED).build()
    }
    AsyncImage(model,null,Modifier.fillMaxSize().graphicsLayer { alpha = opacity() }
        .blur(30.dp, edgeTreatment=BlurredEdgeTreatment.Rectangle),contentScale=ContentScale.Crop)
}

@Composable private fun previewBytes(frame: MomentFrame, load: suspend (String)->ByteArray?): ByteArray? {
    val url = frame.photo?.previewUrl ?: return null
    val until = frame.deadline
    return key(url,until) {
        produceState<ByteArray?>(null) {
            if (until?.hasPassedNow()!=true) {
                val data = load(url)
                if (until == null) value = data
                else if (!until.hasPassedNow()) {
                    value = data
                    delay(-until.elapsedNow())
                    value = null
                }
            }
        }.value
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable internal fun Afterlight(
    state: MomentViewerState, moment: Moment, partner: MomentPerson?, load: suspend (String)->ByteArray?,
    back: ()->Unit, retry: ()->Unit, move: (Int)->Unit, slide: ((Int,ByteArray?)->Unit)?, presented: ()->Unit, videoPresented: (Long)->Unit,
    react: ()->Unit, edit: ()->Unit, delete: ()->Unit, reply: (MomentReference)->Unit, notes: ()->Unit,
    pausedState: MutableState<Boolean>, profile: ((Long)->Unit)?, modal: Boolean, write: (()->Unit)?, actions: @Composable (Long)->Unit,
    canShare:Boolean, appreciation: @Composable ()->Unit,
) {
    val frames = state.frames.ifEmpty { moment.frames() }
    val current = frames.indexOfFirst { it.momentId == moment.id && it.index == state.photo }.coerceAtLeast(0)
    val page = frames[current]
    val visitor = profile != null
    val focused = LocalDiscoverSelected.current
    val scope = rememberCoroutineScope()
    val motion = (scope.coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f) > 0f
    var paused by pausedState
    var muted by remember { mutableStateOf(true) }
    var expanded by remember { mutableStateOf(false) }
    var menu by remember(moment.id) { mutableStateOf(false) }
    var foreground by remember { mutableStateOf(true) }
    var held by remember(page) { mutableStateOf(false) }
    var shown by remember(page,state.bytes,state.playback, focused || page.photo?.video == null) { mutableStateOf(false) }
    var failed by remember(page,state.bytes) { mutableStateOf(false) }
    var playback by remember(page,state.playback) { mutableStateOf(MomentPlaybackEvent("buffering")) }
    MomentLifecycle { foreground = it }
    BackHandler(enabled=expanded && focused) { expanded=false }
    val pager = key(frames.size,current) { rememberPagerState(initialPage=current) { frames.size } }
    val dragged by pager.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragged) { if(dragged) paused=true }
    val previews = mutableMapOf<Int,ByteArray?>()
    val latestMove by rememberUpdatedState<(Int)->Unit> { offset ->
        val destination=current+offset
        if(slide!=null && frames.getOrNull(destination)?.deadline?.hasPassedNow()!=true)
            slide(offset,previews[destination])
        else move(offset)
    }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.drop(1).collect { target ->
            if (target != current) latestMove(target-current)
        }
    }
    fun go(target: Int) {
        if (state.busy || state.loading || pager.isScrollInProgress || target == current) return
        if (target !in frames.indices || !motion) move(target-current)
        else scope.launch { pager.animateScrollToPage(target, animationSpec=momentGlide) }
    }
    val strip = rememberLazyListState()
    LaunchedEffect(current,frames.size) {
        if (motion) strip.animateScrollToItem((current-2).coerceAtLeast(0))
        else strip.scrollToItem((current-2).coerceAtLeast(0))
    }
    // Reuse the page's authorized preview. Only the focused page loads strip neighbours.
    for (i in maxOf(0,current-2)..minOf(frames.lastIndex,current+2)) {
        val f=frames[i]
        previews[i] = key(f) {
            when {
                f.photo == null -> null
                i == current && state.bytes != null -> state.bytes
                i == current && (state.preview != null || !focused) -> state.preview
                !focused -> null
                else -> previewBytes(f, load)
            }
        }
    }
    val scroll = rememberScrollState()
    val caption = key(moment.id) {rememberScrollState()}
    val video = page.photo?.takeIf { it.video != null }
    val verticalDrag = LocalMomentPageMoving.current
    val playing = focused && foreground && verticalDrag != true && !modal && !held && !paused && !menu && !state.busy && !state.loading &&
        !state.imageLoading && state.error==null && state.note.isBlank() && !pager.isScrollInProgress &&
        !scroll.isScrollInProgress && !caption.isScrollInProgress && pager.settledPage==current
    val advance = rememberUpdatedState { if(state.hasNext && motion && !visitor) go(current+1) else paused=true }
    LaunchedEffect(page, foreground, focused, shown, state.imageLoading) {
        if (focused && foreground && !state.imageLoading && (page.photo == null || (shown && video == null))) presented()
    }
    val time = remember(page) { Animatable(0f) }
    LaunchedEffect(page,playing,shown,expanded,frames.size) {
        if(playing && !expanded && video==null && (shown || page.photo==null) && !visitor) {
            time.animateTo(1f, tween(((if(moment.caption.length>180) 12000 else 7000)*(1-time.value)).toInt(),easing=LinearEasing))
            advance.value()
            time.snapTo(0f)
        }
    }
    val white=MomentPalette.white
    val mutedText=white.copy(alpha=.8f)
    val typography=MaterialTheme.typography
    val owner=moment.canEdit
    val name=if(owner) "You" else if(visitor) moment.publicCouple?.name ?: moment.creator.name else partnerDisplayName(moment.creator.id,moment.creator.name,moment.couple)
    val age=ageLabel(minutesBetween(moment.publishedAt,moment.serverTime) ?: 0)
    val left=minutesBetween(moment.serverTime,moment.expiresAt) ?: 0
    val remaining=if(left>=60) "${left/60}h left" else "${left.coerceAtLeast(1)}m left"
    val chat = { reply(MomentReference(moment.id,moment.couple)) }
    val chatColors=ButtonDefaults.buttonColors(containerColor=white,contentColor=MomentPalette.ink)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        MomentWash(state.preview ?: previews[current]) { 1f }
        for(i in listOf(current-1,current+1)) if(i in frames.indices) key(i) {
            MomentWash(previews[i]) { (1f-abs(pager.getOffsetDistanceInPages(i))).coerceIn(0f,1f) }
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
            MomentPalette.night.copy(.59f),MomentPalette.night.copy(.28f),MomentPalette.night.copy(.96f),MomentPalette.night))))
        val h=maxHeight
        val compact=(h<610.dp || LocalDensity.current.fontScale>1.35f) && !expanded
        Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()
            .then(if(compact) Modifier.verticalScroll(scroll, enabled = verticalDrag == null || scroll.maxValue > 0) else Modifier)) {
            Row(Modifier.fillMaxWidth().padding(start=16.dp,end=6.dp,top=6.dp,bottom=6.dp),
                verticalAlignment=Alignment.CenterVertically) {
                if(!expanded) {
                    Row(Modifier.weight(1f).heightIn(min=48.dp).then(if(visitor) Modifier.clickable(
                        role=androidx.compose.ui.semantics.Role.Button,onClickLabel="Their page") {profile?.invoke(moment.couple)}
                        .semantics { contentDescription="Their page" } else Modifier),verticalAlignment=Alignment.CenterVertically) {
                        val identity=moment.publicCouple?.takeIf {visitor}
                        if(identity!=null) Row(horizontalArrangement=Arrangement.spacedBy((-11).dp)) {
                            repeat(2) { i ->
                                GuardedMomentImage(identity.avatars.getOrNull(i),load,null,
                                    Modifier.size(34.dp).clip(CircleShape).border(1.dp,white,CircleShape),avatar=true)
                            }
                        } else GuardedMomentImage(moment.creator.photoUrl,load,null,Modifier.size(36.dp).clip(CircleShape),avatar=true)
                        Column(Modifier.weight(1f).padding(start=9.dp)) {
                            Text(if(visitor) "$name ›" else name,style=typography.titleSmall,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                Icon(if(moment.visibility=="public") Icons.Outlined.Public else Icons.Outlined.Lock,null,Modifier.size(12.dp),tint=mutedText)
                                val audience=if(moment.visibility=="public") "Public" else if(owner) "Just you two" else "Private"
                                Text("  $audience · $age",style=typography.labelSmall,color=mutedText)
                            }
                        }
                    }
                    if(visitor) actions(moment.couple)
                } else Spacer(Modifier.weight(1f))
                if(video!=null) IconButton({muted=!muted}) {
                    Icon(if(muted) Icons.Outlined.VolumeOff else Icons.Outlined.VolumeUp,if(muted) "Unmute" else "Mute")
                }
                if((!visitor && (frames.size>1 || state.hasNext)) || video!=null) IconButton({
                    paused=!paused
                }) {
                    Icon(if(paused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                        stringResource(if(paused) Res.string.moment_resume else Res.string.moment_pause))
                }
                if(!expanded && (owner || moment.canDelete)) Box {
                    IconButton({menu=true}) { Icon(Icons.Outlined.MoreHoriz,stringResource(Res.string.moment_options)) }
                    DropdownMenu(expanded=menu,onDismissRequest={menu=false}) {
                        if(owner) DropdownMenuItem(text={Text(stringResource(Res.string.moment_edit_caption))},onClick={menu=false;edit()})
                        if(moment.canDelete) DropdownMenuItem(text={Text(stringResource(Res.string.moment_delete))},onClick={menu=false;delete()})
                    }
                }
                IconButton({if(expanded) expanded=false else back()}) {
                    Icon(Icons.Outlined.Close,if(expanded) "Back to Moment" else stringResource(Res.string.moment_close))
                }
            }
            if(!expanded && (video!=null || !visitor && frames.size>1)) {
                Row(Modifier.fillMaxWidth().padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically) {
                    LinearProgressIndicator(progress={ if(video==null) time.value else if(playback.durationMs>0)
                        (playback.positionMs.toFloat()/playback.durationMs).coerceIn(0f,1f) else 0f },
                        modifier=Modifier.weight(1f).height(3.dp),color=white,trackColor=white.copy(.22f))
                    Text(if(video==null) "Slideshow" else "${(playback.positionMs/1000)}s",
                        Modifier.padding(start=10.dp),style=typography.labelSmall,color=mutedText)
                }
            }
            // Centre the deck, caption and filmstrip as one unit, even on tall phones.
            Column(if(compact) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().weight(1f),
                verticalArrangement=Arrangement.Center) {
                val area=when {
                    expanded -> Modifier.weight(1f)
                    page.photo==null && frames.size==1 -> Modifier.height(1.dp)
                    compact -> Modifier.height((h*.40f).coerceAtLeast(168.dp))
                    else -> {
                        val media=page.photo
                        val width=media?.width ?: 0
                        val height=media?.height ?: 0
                        val natural=if(width>0 && height>0) (this@BoxWithConstraints.maxWidth*(height.toFloat()/width)).coerceAtMost(h*.52f) else 305.dp
                        Modifier.weight(1f,fill=false).heightIn(max=natural)
                    }
                }
                Box(area.fillMaxWidth(),contentAlignment=Alignment.Center) {
                    HorizontalPager(pager,Modifier.fillMaxSize().testTag("afterlight-pager"),
                        userScrollEnabled=!modal && !state.busy && !state.loading,pageSpacing=12.dp,
                        flingBehavior=PagerDefaults.flingBehavior(pager,snapAnimationSpec=momentGlide)) { i ->
                        val frame=frames[i]
                        val inset=if(!expanded && (frame.photo?.height ?: 0) > (frame.photo?.width ?: 0)) 20.dp else 0.dp
                        Box(Modifier.fillMaxSize().padding(horizontal=inset),contentAlignment=Alignment.Center) {
                            // Keep the already decoded poster mounted underneath the full image
                            // until Coil has drawn it, or the native video reports its first frame.
                            if (i == current && state.preview != null && video == null) {
                                MomentImage(state.preview, null, Modifier.fillMaxSize(), ContentScale.Fit)
                            }
                            if(frame.photo==null || i!=current || state.bytes==null && state.playback==null) {
                                if (i != current || state.preview == null)
                                    previews[i]?.let { MomentImage(it,null,Modifier.fillMaxSize(),ContentScale.Fit) }
                                if(frame.photo==null && i!=current) Icon(Icons.Outlined.Notes,null)
                            } else if(video!=null && state.playback!=null && focused) {
                                MomentVideoPlayer(state.playback,playing,muted,Modifier.fillMaxSize(),embedded=true) { event ->
                                    playback=event
                                    if(event.firstFrame && !shown) { shown=true;videoPresented(video.id) }
                                    if(event.state=="paused") paused=true
                                    if(event.state=="ended") advance.value()
                                }
                            } else if(state.bytes!=null && video==null) {
                                val desc=if(visitor) "Public Moment photo" else stringResource(Res.string.moment_photo,state.photo+1,moment.photos.size)
                                val quality by animateFloatAsState(
                                    if (shown || state.preview == null || !motion || video != null) 1f else 0f,
                                    tween(125), label = "Full resolution"
                                )
                                MomentImage(state.bytes,desc,Modifier.fillMaxSize().graphicsLayer { alpha = quality },ContentScale.Fit,
                                    {if(video==null) shown=true},{failed=true})
                            }
                            if (i == current && video != null && !shown) {
                                (state.preview ?: state.bytes)?.let { poster ->
                                    MomentImage(poster, null, Modifier.fillMaxSize(), ContentScale.Fit)
                                }
                            }
                            if(i==current && frame.photo!=null) Box(Modifier.fillMaxSize().semantics {
                                onClick(if(expanded) "Back to Moment" else "Enlarge") {
                                    expanded=!expanded;true
                                }
                            }.pointerInput(page) {
                                detectTapGestures(onPress={held=true;try {tryAwaitRelease()} finally {held=false}},
                                    onTap={expanded=!expanded})
                            })
                        }
                    }
                    if(!expanded && page.photo!=null && frames.size>1) {
                        if(current>0) IconButton({go(current-1)},Modifier.align(Alignment.CenterStart).padding(6.dp)
                            .background(MomentPalette.night.copy(.44f),CircleShape)) { Icon(Icons.Outlined.ChevronLeft,"Previous photo") }
                        if(current<frames.lastIndex) IconButton({go(current+1)},Modifier.align(Alignment.CenterEnd).padding(6.dp)
                            .background(MomentPalette.night.copy(.44f),CircleShape)) { Icon(Icons.Outlined.ChevronRight,"Next photo") }
                    }
                    if(state.preview == null && (state.loading || state.imageLoading || (state.playback!=null && playback.state=="buffering" && !paused)))
                        CircularProgressIndicator(color=white)
                }
                val error=state.error ?: if(failed || playback.state=="failed") "Couldn’t open this Moment." else null
                if(error!=null) Row(Modifier.padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text(error,Modifier.weight(1f),style=typography.bodySmall,maxLines=3,overflow=TextOverflow.Ellipsis)
                    TextButton(retry) {Text("Try again",color=white)}
                }
                // A short caption must not intercept a swipe intended for Discover.
                if(!expanded && moment.caption.isNotBlank()) Text(moment.caption,Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=14.dp)
                    .heightIn(max=if(page.photo==null) h*.36f else h*.13f).verticalScroll(caption, enabled = verticalDrag == null || caption.maxValue > 0),style=typography.bodyLarge)
                if(frames.size>1 || state.hasPrevious || state.hasNext)
                Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
                    if(state.hasPrevious && current==0 || expanded && current>0) IconButton({go(current-1)}) {
                        Icon(Icons.Outlined.ChevronLeft,"Previous Moment")
                    }
                    if(!expanded && frames.size>1) LazyRow(Modifier.weight(1f),state=strip,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        itemsIndexed(frames,key={_,f->"${f.momentId}-${f.index}"}) { i,f ->
                            val selected=current==i
                            val scale by animateFloatAsState(if(selected) 1f else .94f,tween(230))
                            Column(Modifier.width(48.dp).semantics { contentDescription="Moment ${i+1} of ${frames.size}" }.selectable(selected,onClick={paused=true;go(i)}).testTag("afterlight-thumb-$i"),
                                horizontalAlignment=Alignment.CenterHorizontally) {
                                Box(Modifier.size(46.dp,52.dp).graphicsLayer { scaleX=scale;scaleY=scale }.clip(MomentPalette.tile).background(white.copy(.14f))
                                    .then(if(selected) Modifier.border(2.dp,white,MomentPalette.tile) else Modifier),contentAlignment=Alignment.Center) {
                                    val pixels=previews[i]
                                    if(pixels!=null) MomentImage(pixels,null,Modifier.fillMaxSize().alpha(if(selected) 1f else .72f))
                                    else if(f.photo!=null && abs(i-current)>2) {
                                        previewBytes(f,load)?.let { MomentImage(it,null,Modifier.fillMaxSize()) }
                                    } else Icon(if(f.photo==null) Icons.Outlined.Notes else Icons.Outlined.Photo,null)
                                    if(f.photo?.video!=null) Icon(Icons.Outlined.PlayArrow,null)
                                }
                                Spacer(Modifier.padding(top=6.dp).size(12.dp,2.dp).background(if(selected) white else white.copy(0f),CircleShape))
                            }
                        }
                    } else Spacer(Modifier.weight(1f))
                    if(frames.size>1) Text("${current+1} / ${frames.size}",Modifier.padding(start=8.dp),color=mutedText,style=typography.labelMedium)
                    if(expanded) Spacer(Modifier.weight(1f))
                    if(state.hasNext && current==frames.lastIndex || expanded && current<frames.lastIndex) IconButton({go(current+1)}) {
                        Icon(Icons.Outlined.ChevronRight,"Next Moment")
                    }
                }
            }
            if(!expanded) Column(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=10.dp)) {
                HorizontalDivider(color=white.copy(.16f))
                Spacer(Modifier.height(12.dp))
                when {
                    visitor -> {
                        if(state.noteSent) Text("Your appreciation was sent",style=typography.bodyMedium)
                        FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp,Alignment.CenterHorizontally),
                            verticalArrangement=Arrangement.spacedBy(6.dp)) {
                            Button({write?.invoke()},Modifier.heightIn(min=48.dp),colors=chatColors,
                                contentPadding=PaddingValues(horizontal=12.dp)) {
                                Icon(Icons.Outlined.MailOutline,null,Modifier.size(18.dp))
                                Text("Appreciate",Modifier.padding(start=6.dp))
                            }
                            IconButton(notes,Modifier.size(48.dp).background(white.copy(.12f),CircleShape)) {
                                Icon(Icons.Outlined.ChatBubbleOutline,"Your appreciations",tint=white)
                            }
                            if(canShare) Button({reply(MomentReference(moment.id,moment.couple,publicShare=true))},
                                Modifier.widthIn(max=168.dp).heightIn(min=48.dp),
                                colors=ButtonDefaults.buttonColors(containerColor=white.copy(.13f),contentColor=white),
                                contentPadding=PaddingValues(horizontal=12.dp)) {
                                val who=partner?.let { partnerDisplayName(it.id,it.name) } ?: "partner"
                                Icon(Icons.AutoMirrored.Outlined.Send,null,Modifier.size(16.dp))
                                Text("Show $who",Modifier.padding(start=4.dp),style=typography.labelMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
                            }
                        }
                    }
                    moment.canReply -> {
                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            Button(chat,Modifier.weight(1f).heightIn(min=48.dp),colors=chatColors) {
                                Icon(Icons.Outlined.ChatBubbleOutline,null,Modifier.size(18.dp))
                                Text("  Reply to $name",maxLines=2,overflow=TextOverflow.Ellipsis)
                            }
                            IconToggleButton(moment.reacted,{react()},enabled=!state.busy,modifier=Modifier.background(white.copy(.11f),CircleShape)) {
                                Icon(if(moment.reacted) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                    stringResource(if(moment.reacted) Res.string.moment_unreact else Res.string.moment_react),
                                    tint=if(moment.reacted) MomentPalette.heart else white)
                            }
                        }
                    }
                    owner -> {
                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            GuardedMomentImage(partner?.photoUrl,load,null,Modifier.size(36.dp).clip(CircleShape),avatar=true)
                            Column(Modifier.weight(1f)) {
                                val who=partner?.let { partnerDisplayName(it.id,it.name,moment.couple) }
                                Text(when {
                                    moment.partnerReacted -> (who ?: "Your partner")+" sent a heart"
                                    moment.partnerSeenAt==null -> "Not seen yet"
                                    who!=null -> "Seen by $who"
                                    else -> "Seen"
                                },style=typography.labelLarge,fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis)
                                Text(remaining,color=mutedText,style=typography.bodySmall)
                            }
                            IconButton(chat,Modifier.size(48.dp).background(white.copy(.12f),CircleShape)) {
                                Icon(Icons.Outlined.ChatBubbleOutline,"Open chat")
                            }
                            if(moment.visibility=="public") IconButton(notes,Modifier.size(48.dp).background(white.copy(.12f),CircleShape)) {
                                Icon(Icons.Outlined.MailOutline,"Received notes")
                            }
                        }
                    }
                    else -> appreciation()
                }
            }
        }
    }
}
