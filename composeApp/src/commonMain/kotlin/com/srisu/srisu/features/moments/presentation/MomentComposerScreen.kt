package com.srisu.srisu.features.moments.presentation

import com.srisu.srisu.theme.selectedSurface
import androidx.compose.foundation.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.srisu.srisu.core.identity.LocalPartnerNames
import com.srisu.srisu.core.identity.partnerDisplayName
import org.jetbrains.compose.resources.painterResource
import kotlinx.coroutines.flow.drop
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.srisu.srisu.components.SriSuButton
import com.srisu.srisu.components.SriSuButtonSize
import com.srisu.srisu.components.DraftEditor
import com.srisu.srisu.components.rememberDraftEditor
import com.srisu.srisu.features.couplechat.presentation.rememberNativeChatMedia
import com.srisu.srisu.features.moments.data.*
import com.srisu.srisu.theme.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import srisu.composeapp.generated.resources.*

@Composable fun MomentComposerScreen(couple: Long,onBack: ()->Unit,onPublished: (Long)->Unit,
    vm: MomentComposerViewModel=koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val native=rememberNativeChatMedia()
    val videoPicker=rememberMomentVideoPicker()
    val scope=rememberCoroutineScope()
    var picking by remember { mutableStateOf(false) }
    var pickerEpoch by remember { mutableIntStateOf(0) }
    LaunchedEffect(couple) { vm.open(couple) }
    DisposableEffect(native) { onDispose { native.close();videoPicker.close() } }
    LaunchedEffect(state.publishedId,state.discarded) { state.publishedId?.let(onPublished); if(state.discarded) onBack() }
    MomentComposerContent(state,vm::image,vm::caption,vm::audience,vm::remove,vm::reorder,vm::share,vm::restore,vm::discard,onBack,
        picking=picking,onCrop=vm::crop,playback=vm::playback,onCancelUpload={pickerEpoch++;videoPicker.cancel();picking=false;if(state.busy) vm.cancelUpload()},onPick={source->
            if(!picking) {
                picking=true
                val stamp=vm.pickerStamp()
                val ownEpoch=++pickerEpoch
                if(source=="video" || source=="record-video") {
                    val receive: (MomentVideoSelection)->Unit = {result -> scope.launch {if(ownEpoch==pickerEpoch) {picking=false;vm.pickedVideo(result,stamp)} else result.video?.let(::removeMomentVideoFile)}}
                    if(source=="record-video") videoPicker.record(receive) else videoPicker.pick(receive)
                }
                else if(source=="photo") native.pickPhotos(vm.remainingPhotoSlots()) { batch ->
                    scope.launch { if(ownEpoch==pickerEpoch) {picking=false; vm.pickedPhotos(batch,stamp)} }
                } else native.pick(source) { raw,bytes -> scope.launch { if(ownEpoch==pickerEpoch) {picking=false; vm.picked(raw,bytes,stamp)} } }
            }
        })
}

/** One safe-area shell; only the body scrolls, so publication stays reachable at any text size. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class,ExperimentalLayoutApi::class)
@Composable internal fun MomentComposerContent(
    state: MomentComposerState, image: suspend (String) -> ByteArray?,
    onCaption: (String) -> Unit, onAudience: (String) -> Unit, onRemove: (String) -> Unit,
    onReorder: (String, Int) -> Unit, onShare: () -> Unit, onRetry: () -> Unit,
    onDiscard: () -> Unit, onBack: () -> Unit, onPick: (String) -> Unit,
    picking: Boolean = false, initialCaptionEditing: Boolean = false,
    onCrop: (String, MomentCrop?) -> Unit = { _, _ -> },
    playback: suspend (String)->MomentResult<MomentPlayback> = {com.srisu.srisu.core.data.remote.NetworkAPIResult.Error("Video unavailable")},
    onCancelUpload: ()->Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val space = MaterialTheme.spacing
    val enabled = !state.loading && !state.busy && !picking && state.record?.publication == null
    var leave by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var editing by rememberSaveable { mutableStateOf(initialCaptionEditing) }

    var fillAspect by rememberSaveable { mutableDoubleStateOf(1.5) }
    var cropping by rememberSaveable { mutableStateOf<String?>(null) }
    var library by remember { mutableStateOf(false) }
    var audience by remember { mutableStateOf(false) }
    var confirmPublic by remember { mutableStateOf(false) }
    val public = state.record?.visibility == "public"
    val paper = if (colors.background.luminance() < .5f) MomentPalette.paperDark else MomentPalette.paper
    val names = LocalPartnerNames.current
    val partner = partnerDisplayName(names.partnerId, "partner", state.record?.couple)
    val requestShare = {
        if (public && state.record?.publication == null) confirmPublic = true else onShare()
    }
    var cameraMenu by remember { mutableStateOf(false) }
    val captionEditor = rememberDraftEditor(state.record?.caption.orEmpty())
    val portraitScroll = rememberScrollState()
    val detailsScroll = rememberScrollState()
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val done = { focus.clearFocus(); keyboard?.hide(); editing = false }
    val cropPhoto = state.photos.firstOrNull { it.id == cropping }
    if (cropPhoto != null && enabled) {
        MomentPhotoEditor(cropPhoto, image, state.record?.crops?.get(cropPhoto.id),
            fillAspect = fillAspect, onCancel = { cropping = null }, onApply = { onCrop(cropPhoto.id, it); cropping = null })
        return
    }
    val back = {
        if (editing) done()
        else if (state.photos.isNotEmpty() || state.record?.caption?.isNotBlank() == true || state.busy) leave = true
        else onBack()
    }
    MomentSystemBars(lightTop=true,lightBottom=colors.surface.luminance()>.5f)
    BackHandler(onBack = back)
    Surface(Modifier.fillMaxSize(), color = colors.surface) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            Image(painterResource(Res.drawable.postcard_scene), null, Modifier.fillMaxSize(),
                contentScale = if(maxWidth>maxHeight) ContentScale.Crop else ContentScale.FillBounds)
        }
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
            // Height changes from the keyboard must not switch a portrait phone to a two-pane layout.
            val wide = maxWidth >= 500.dp && maxWidth > maxHeight
            // Stay in focused editing until Done/Back; dismissing the IME must not remount and refocus the field.
            val compactEditor = editing

            val previewHeight = (maxHeight * MomentComposerTokens.previewFraction)
                .coerceIn(MomentComposerTokens.previewMinHeight, MomentComposerTokens.previewMaxHeight)
            Column(Modifier.widthIn(max = if(wide) MomentComposerTokens.maxWidth else 480.dp).fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = space.small), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = back) { Icon(Icons.Outlined.Close, stringResource(Res.string.moment_close),tint=MomentPalette.skyInk) }
                    Text(stringResource(if (compactEditor) Res.string.moment_caption_label else Res.string.moment_new),
                        Modifier.weight(1f), textAlign=TextAlign.Center, style = MaterialTheme.typography.titleMedium, color=MomentPalette.skyInk)
                    if(!editing && !state.busy && !picking) {
                        if(state.photos.isEmpty() && state.record?.caption.isNullOrBlank()) IconButton(onClick={editing=true},enabled=enabled) { Icon(Icons.Outlined.Edit,stringResource(Res.string.moment_text_description),tint=MomentPalette.skyInk) }
                        else Spacer(Modifier.width(48.dp))
                    }
                    if(state.busy || picking) TextButton(onClick=onCancelUpload) {Text(if(picking) "Cancel" else "Pause")}
                    if (editing) TextButton(onClick = done, modifier = Modifier.testTag("moment-caption-done")) { Text(stringResource(Res.string.moment_caption_done)) }
                }
                if (state.loading || picking) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (compactEditor) {
                    // A short landscape IME must not squeeze the editable text between two toolbars.
                    MomentCaptionField(state.record?.caption.orEmpty(), true, enabled, onCaption, { editing = true }, done,
                        captionEditor, Modifier.weight(1f).padding(horizontal = space.medium).padding(bottom = space.small), expanded = true)
                } else {
                    val stacked = LocalDensity.current.fontScale>1.4f || this@BoxWithConstraints.maxWidth<310.dp
                    val content: @Composable () -> Unit = {
                        val photo = state.photos.getOrNull(selected) ?: state.photos.lastOrNull()
                        val index = selected.coerceIn(0, (state.photos.size-1).coerceAtLeast(0))
                        val scope = rememberCoroutineScope()
                        val pager = key(state.photos.map { it.id }) {
                            rememberPagerState(initialPage = index) { state.photos.size }
                        }
                        LaunchedEffect(pager) {
                            if (state.photos.isNotEmpty()) {
                                pager.scrollToPage(index)
                                snapshotFlow { pager.settledPage }.drop(1).collect { selected = it }
                            }
                        }
                        Box(Modifier.fillMaxWidth().padding(horizontal=space.gutter,vertical=space.small)) {
                            Box(Modifier.matchParentSize().rotate(-4f).background(paper.copy(alpha=.86f),MomentPalette.card))
                            Surface(Modifier.fillMaxWidth(),shape=MomentPalette.card,color=paper,shadowElevation=4.dp) {
                                Column(Modifier.padding(10.dp), horizontalAlignment=Alignment.CenterHorizontally) {
                                    if (photo == null) {
                                        Image(painterResource(Res.drawable.postcard_art),null,
                                            if(stacked) Modifier.height(50.dp) else Modifier.padding(top=space.medium).size(162.dp,100.dp))
                                        Text(if (picking) stringResource(Res.string.moment_opening) else "Send a little postcard",
                                            Modifier.padding(top=space.small),style=MaterialTheme.typography.titleMedium,textAlign=TextAlign.Center)
                                        Text("Up to 5 photos or videos · 60s per clip",
                                            Modifier.padding(vertical=space.small),style=MaterialTheme.typography.bodySmall,
                                            color=colors.onSurfaceVariant,textAlign=TextAlign.Center)
                                        FlowRow(Modifier.fillMaxWidth().padding(horizontal=space.small,vertical=space.small),
                                            maxItemsInEachRow=if(stacked) 1 else 2,verticalArrangement=Arrangement.spacedBy(space.small),
                                            horizontalArrangement=Arrangement.spacedBy(space.small)) {
                                            Button({library=true},Modifier.weight(1f).heightIn(min=46.dp).testTag("moment-library"),
                                                enabled=enabled,contentPadding=PaddingValues(6.dp),
                                                colors=ButtonDefaults.buttonColors(containerColor=colors.onSurface,contentColor=colors.surface)) {
                                                Icon(Icons.Outlined.PhotoLibrary,null,Modifier.size(18.dp))
                                                Text("Library",Modifier.padding(start=space.tiny))
                                            }
                                            FilledTonalButton({cameraMenu=true},Modifier.weight(1f).heightIn(min=46.dp),
                                                enabled=enabled,contentPadding=PaddingValues(6.dp),
                                                colors=ButtonDefaults.filledTonalButtonColors(containerColor=colors.surfaceContainerHigh,contentColor=colors.onSurface)) {
                                                Icon(Icons.Outlined.PhotoCamera,"Open camera",Modifier.size(18.dp))
                                                Text("Camera",Modifier.padding(start=space.tiny))
                                            }
                                        }
                                    } else {
                                        HorizontalPager(pager,Modifier.fillMaxWidth().height(previewHeight.coerceAtMost(235.dp))
                                            .onSizeChanged { if (it.height>0) fillAspect=it.width.toDouble()/it.height }
                                            .testTag("postcard-pager"),userScrollEnabled=enabled,
                                            flingBehavior=PagerDefaults.flingBehavior(pager,snapAnimationSpec=momentGlide)) { page ->
                                            val item=state.photos[page]
                                            val pixels=rememberMomentPixels(item,image)
                                            val description=stringResource(Res.string.moment_photo_selected,page+1,state.photos.size)
                                            if(item.video!=null || item.remote?.video!=null) {
                                                MomentVideoPreview(item,playback,enabled && !pager.isScrollInProgress && page==index,Modifier.fillMaxSize()) {
                                                    MomentFramedPhoto(pixels,MomentCrop.Full,description,Modifier.fillMaxSize())
                                                }
                                            } else MomentFramedPhoto(pixels,state.record?.crops?.get(item.id) ?: MomentCrop.Full,
                                                description,Modifier.fillMaxSize().testTag("moment-photo-preview")
                                                    .clickable(enabled=enabled){cropping=item.id},paper=true)
                                        }
                                    }
                                    if(photo!=null || !state.record?.caption.isNullOrBlank())
                                        MomentCaptionField(state.record?.caption.orEmpty(),false,enabled,onCaption,{editing=true},done,captionEditor)
                                }
                            }
                            Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp)) {
                                val n=(size.width/10.dp.toPx()).toInt().coerceAtLeast(1)
                                val r=size.width/(2*n)
                                repeat(n) {drawCircle(paper,r,androidx.compose.ui.geometry.Offset((it*2+1)*r,0f))}
                            }
                        }
                        if(photo!=null) {
                            val strip=androidx.compose.foundation.lazy.rememberLazyListState()
                            LaunchedEffect(index) {strip.animateScrollToItem(index)}
                            LazyRow(Modifier.padding(horizontal=space.medium,vertical=space.small).selectableGroup(),state=strip,
                                horizontalArrangement=Arrangement.spacedBy(space.small)) {
                                itemsIndexed(state.photos,key={_,p->p.id}) { n,item ->
                                    Box(Modifier.size(48.dp).testTag("postcard-thumb-$n").clip(MomentPalette.tile)
                                        .selectable(n==index,enabled=enabled,role=Role.Tab){scope.launch{pager.animateScrollToPage(n,animationSpec=momentGlide)}}
                                        .then(if(n==index) Modifier.border(2.dp,MomentPalette.white,MomentPalette.tile) else Modifier)
                                        .padding(3.dp).clip(MomentPalette.tile)) {
                                        val desc=stringResource(Res.string.moment_photo_select,n+1)
                                        if(item.bytes!=null) MomentImage(item.bytes,desc,Modifier.fillMaxSize())
                                        else GuardedMomentImage(item.remote?.image,image,desc,Modifier.fillMaxSize())
                                        if(item.video!=null || item.remote?.video!=null) Icon(Icons.Outlined.PlayArrow,"Video",Modifier.align(Alignment.Center),tint=colors.onMedia)
                                    }
                                }
                                if(state.photos.size<MAX_PHOTOS) item {
                                    FilledIconButton({library=true},Modifier.size(48.dp),enabled=enabled,shape=MomentPalette.tile,
                                        colors=IconButtonDefaults.filledIconButtonColors(containerColor=paper,contentColor=colors.onSurface)){
                                        Icon(Icons.Outlined.Add,stringResource(Res.string.moment_photo_add))
                                    }
                                }
                            }
                            Surface(Modifier.padding(horizontal=space.medium,vertical=space.small),shape=if(stacked) MaterialTheme.shapes.large else CircleShape,color=colors.surface) {
                                FlowRow(horizontalArrangement=Arrangement.Center, itemVerticalAlignment=Alignment.CenterVertically) {
                                    if(photo.video==null && photo.remote?.video==null)
                                        TextButton({cropping=photo.id},Modifier.testTag("moment-photo-crop"),enabled=enabled) {
                                            Icon(Icons.Outlined.Crop,null,Modifier.size(18.dp)); Text(" Adjust")
                                        }
                                    IconButton({onReorder(photo.id,-1);selected=index-1},enabled=enabled && index>0){
                                        Icon(Icons.AutoMirrored.Outlined.ArrowBack,stringResource(Res.string.moment_photo_earlier))}
                                    IconButton({onReorder(photo.id,1);selected=index+1},enabled=enabled && index<state.photos.lastIndex){
                                        Icon(Icons.AutoMirrored.Outlined.ArrowForward,stringResource(Res.string.moment_photo_later))}
                                    IconButton({onRemove(photo.id);selected=(index-1).coerceAtLeast(0)},enabled=enabled){
                                        Icon(Icons.Outlined.DeleteOutline,stringResource(Res.string.moment_photo_remove))}
                                    IconButton({cameraMenu=true},enabled=enabled && state.photos.size<MAX_PHOTOS){
                                        Icon(Icons.Outlined.PhotoCamera,"Open camera")}
                                }
                            }
                        }
                    }
                    val footer: @Composable () -> Unit = {
                        Surface(shape=MomentPalette.dock,color=colors.surface) {
                            Column(Modifier.fillMaxWidth().padding(horizontal=space.medium, vertical=space.small)) {
                                state.error?.let {
                                    MomentError(it,if(state.busy) null else { { if(state.record?.publication!=null) onShare() else onRetry() } })
                                    if(!state.busy) TextButton(onClick=onDiscard) {Text(stringResource(Res.string.moment_discard))}
                                }
                                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
                                    FilledTonalButton({audience=true},Modifier.weight(1f,fill=false).testTag("moment-audience"),
                                        enabled=enabled, contentPadding=PaddingValues(horizontal=space.compact,vertical=space.small),
                                        colors=ButtonDefaults.filledTonalButtonColors(containerColor=colors.surfaceContainerLow,contentColor=colors.onSurface)) {
                                        Icon(if(public) Icons.Outlined.Public else Icons.Outlined.Lock,null,Modifier.size(space.medium))
                                        Text(stringResource(if(public) Res.string.moment_public_title else Res.string.moment_private_title),
                                            Modifier.padding(horizontal=space.tiny).weight(1f,fill=false))
                                        Icon(Icons.Outlined.KeyboardArrowDown,null,Modifier.size(space.medium))
                                    }
                                    Row(verticalAlignment=Alignment.CenterVertically) {
                                        Icon(Icons.Outlined.Schedule,null,Modifier.size(space.medium))
                                        Text(" 24 hours",style=MaterialTheme.typography.bodySmall)
                                    }
                                }
                                MomentShareFooter(state,picking,partner,requestShare)
                            }
                        }
                    }
                    if(wide) Row(Modifier.weight(1f),verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).verticalScroll(portraitScroll),horizontalAlignment=Alignment.CenterHorizontally) {content()}
                        Box(Modifier.weight(1f).verticalScroll(detailsScroll)) {footer()}
                    } else {
                        val scrollAll = this@BoxWithConstraints.maxHeight<380.dp || state.error!=null
                        Column(Modifier.weight(1f).then(if(scrollAll) Modifier.verticalScroll(portraitScroll) else Modifier),
                            verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally) {
                            Column(Modifier.fillMaxWidth().then(if(scrollAll) Modifier else Modifier.weight(1f).verticalScroll(portraitScroll)),
                                verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally) {content()}
                            footer()
                        }
                    }
                }
            }
        }
    }
    if(library && enabled) AlertDialog(onDismissRequest={library=false}, title={Text("Library")},text={
        Column {
            TextButton({library=false;onPick("photo")},Modifier.fillMaxWidth().testTag("moment-add-first-photo")) {
                Icon(Icons.Outlined.PhotoLibrary,null); Text(" Choose photos",Modifier.weight(1f))
            }
            TextButton({library=false;onPick("video")},Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.VideoLibrary,null); Text(" Choose a video",Modifier.weight(1f))
            }
        }
    },confirmButton={},dismissButton={TextButton({library=false}){Text("Cancel")}})
    if(audience && enabled) AlertDialog(onDismissRequest={audience=false}, title={Text("Who can see this?")},text={
        Column(Modifier.selectableGroup().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(space.small)) {
            MomentAudienceOption(stringResource(Res.string.moment_private_title),stringResource(Res.string.moment_private_body),
                Icons.Outlined.Lock,!public,true) {onAudience("private");audience=false}
            MomentAudienceOption(stringResource(Res.string.moment_public_title),stringResource(Res.string.moment_public_body),
                Icons.Outlined.Public,public,true) {onAudience("public");audience=false}
        }
    },confirmButton={TextButton({audience=false}){Text("Cancel")}})
    if(confirmPublic && enabled && public) AlertDialog(onDismissRequest={confirmPublic=false},title={Text("Share publicly?")},
        text={Text(stringResource(Res.string.moment_public_note))},confirmButton={
            TextButton({confirmPublic=false;onShare()},Modifier.testTag("confirm-public")){Text(stringResource(Res.string.moment_share_public))}
        },dismissButton={TextButton({confirmPublic=false}){Text("Cancel")}})
    if (cameraMenu && enabled) AlertDialog(onDismissRequest = { cameraMenu = false },
        title = { Text("Camera") },
        text = { Column {
            TextButton(onClick = { cameraMenu = false; onPick("camera") }, modifier = Modifier.fillMaxWidth().heightIn(min = space.touchTarget)) {
                Icon(Icons.Outlined.PhotoCamera, null); Spacer(Modifier.width(space.small)); Text("Take photo", Modifier.weight(1f), textAlign = TextAlign.Start)
            }
            TextButton(onClick = { cameraMenu = false; onPick("record-video") }, modifier = Modifier.fillMaxWidth().heightIn(min = space.touchTarget).testTag("moment-record-video")) {
                Icon(Icons.Outlined.Videocam, null); Spacer(Modifier.width(space.small)); Text("Record video · up to 60s", Modifier.weight(1f), textAlign = TextAlign.Start)
            }
        } }, confirmButton = {}, dismissButton = { TextButton(onClick = { cameraMenu = false }) { Text("Cancel") } })
    if (leave) AlertDialog(onDismissRequest = { leave = false }, title = { Text(stringResource(Res.string.moment_leave_title)) },
        text = { Text(stringResource(if (state.busy) Res.string.moment_leave_busy else Res.string.moment_leave_body)) },
        confirmButton = { TextButton(onClick = { leave = false; if (!state.busy) onBack() }) {
            Text(stringResource(if (state.busy) Res.string.moment_leave_stay else Res.string.moment_leave_keep))
        } },
        dismissButton = { if (!state.busy) TextButton(onClick = { leave = false; onDiscard() }) { Text(stringResource(Res.string.moment_leave_discard)) } })
}

@Composable private fun MomentVideoPreview(photo:LocalMomentPhoto,playback:suspend (String)->MomentResult<MomentPlayback>,enabled:Boolean,modifier:Modifier,poster:@Composable ()->Unit) {
    var playing by remember(photo.id) {mutableStateOf(false)}
    var started by remember(photo.id) {mutableStateOf(false)}
    var muted by remember {mutableStateOf(true)}
    var foreground by remember {mutableStateOf(true)}
    var retry by remember(photo.id) {mutableIntStateOf(0)}
    var event by remember(photo.id,retry) {mutableStateOf(MomentPlaybackEvent("buffering"))}
    MomentLifecycle {foreground=it}
    val source by produceState<MomentPlayback?>(null,photo.id,retry,photo.remote?.video?.state) {
        value=photo.video?.let {MomentPlayback(it.path,durationMs=it.durationMs)}
            ?: photo.remote?.video?.takeIf {it.state=="ready"}?.let {(playback(it.id) as? com.srisu.srisu.core.data.remote.NetworkAPIResult.Success)?.response}
    }
    val colors=MaterialTheme.colorScheme
    val space=MaterialTheme.spacing
    Box(modifier.semantics {stateDescription=if(event.firstFrame) "Video ready" else if(event.state=="failed") "Video unavailable" else "Video loading"}) {
        if(started) source?.let {key(photo.id,retry) {MomentVideoPlayer(it,playing && foreground && enabled,muted,Modifier.fillMaxSize(),embedded=true) {next ->
            event=next;if(next.state in listOf("ended","paused","failed"))playing=false
        }}}
        if(!event.firstFrame) poster()
        if(source==null || event.state=="failed") Column(Modifier.align(Alignment.Center).padding(space.medium),horizontalAlignment=Alignment.CenterHorizontally) {
            Text(if(photo.remote?.video?.state in listOf("queued","processing")) "Preparing video" else "Video preview unavailable",color=colors.onMedia)
            TextButton(onClick={retry++}) {Text("Retry",color=colors.onMedia)}
        } else {
            if(event.state=="buffering" && playing) CircularProgressIndicator(Modifier.align(Alignment.Center),color=colors.onMedia)
            Box(Modifier.align(Alignment.Center)) {
                MomentChromeButton(if(playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    if(playing) "Pause video" else "Play video", {started=true;playing=!playing}, enabled=enabled)
            }
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(space.small),verticalAlignment=Alignment.CenterVertically) {
                val seconds=((photo.video?.durationMs ?: photo.remote?.video?.durationMs ?: 0)/1000).toInt()
                Text("${seconds/60}:${(seconds%60).toString().padStart(2,'0')} · Video",Modifier.weight(1f),color=colors.onMedia,style=MaterialTheme.typography.labelMedium)
                IconButton(onClick={muted=!muted}) {Icon(if(muted) Icons.Outlined.VolumeOff else Icons.Outlined.VolumeUp,if(muted) "Turn sound on" else "Mute video",tint=colors.onMedia)}
            }
        }
    }
}

@Composable private fun MomentCaptionField(
    caption: String, editing: Boolean, enabled: Boolean, onCaption: (String) -> Unit, onEdit: () -> Unit, onDone: () -> Unit,
    editor: DraftEditor, modifier: Modifier = Modifier, expanded: Boolean = false,
) {
    val space = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme
    val label = stringResource(Res.string.moment_text_description)
    if (editing) {
        val focus = remember { FocusRequester() }
        val reveal = remember { BringIntoViewRequester() }
        val keyboardHeight = WindowInsets.ime.getBottom(LocalDensity.current)
        LaunchedEffect(Unit) { focus.requestFocus() }
        LaunchedEffect(keyboardHeight) {
            // Wait for the resized scroll viewport before revealing the whole field and counter.
            withFrameNanos { }
            reveal.bringIntoView()
        }
        Column(modifier.bringIntoViewRequester(reveal), verticalArrangement = Arrangement.spacedBy(space.tiny)) {
            BasicTextField(editor.value, { next -> if (next.text.length <= 1000 && editor.edit(next)) onCaption(next.text) },
                enabled = enabled, maxLines = 4, cursorBrush = SolidColor(colors.primary),
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { onDone() }),
                modifier = (if (expanded) Modifier.weight(1f) else Modifier).fillMaxWidth().focusRequester(focus).semantics { contentDescription = label }
                    .clip(MaterialTheme.shapes.medium).background(colors.surfaceContainerLow)
                    .border(MomentTokens.outline, colors.outlineVariant, MaterialTheme.shapes.medium).padding(if (expanded) space.compact else space.medium),
                decorationBox = { inner -> Box {
                    if (editor.value.text.isEmpty()) Text(stringResource(Res.string.moment_caption_hint), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    inner()
                } })
            if (!expanded) Text(stringResource(Res.string.moment_caption_count, editor.value.text.length), Modifier.align(Alignment.End),
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    } else {
        Surface(onClick = onEdit, enabled = enabled, shape = MaterialTheme.shapes.medium, color = colors.transparent,
            modifier = modifier.fillMaxWidth().semantics { contentDescription = label }) {
            Row(Modifier.heightIn(min = space.touchTarget).padding(space.compact), horizontalArrangement = Arrangement.spacedBy(space.compact),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Edit, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
                Text(caption.ifBlank { stringResource(Res.string.moment_caption_hint) }, Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium, color = if (caption.isBlank()) colors.onSurfaceVariant else colors.onSurface,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)

            }
        }
    }
}

@Composable private fun MomentAudienceOption(
    title: String, body: String, icon: ImageVector, selected: Boolean, enabled: Boolean, onClick: () -> Unit,
) {
    val space = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
        .background(if (selected) colors.selectedSurface else colors.surfaceContainerLow)
        .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
        .padding(horizontal = space.compact, vertical = space.small), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(space.compact)) {
        Icon(icon, null, Modifier.size(space.icon), tint = colors.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(body, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        RadioButton(selected, onClick = null, enabled = enabled, modifier = Modifier.size(space.chromeIcon))
    }
}

@Composable private fun MomentShareFooter(state: MomentComposerState, picking: Boolean, partner: String, onShare: () -> Unit) {
    val space = MaterialTheme.spacing
    Column(Modifier.fillMaxWidth().padding(vertical = space.small), verticalArrangement = Arrangement.spacedBy(space.small)) {
        if (state.busy) {
            Text(state.stage, style = MaterialTheme.typography.bodySmall)
            if (state.progress == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
        }
        val label = when {
            state.record?.publication != null && !state.busy -> Res.string.moment_check_publication
            state.record?.visibility == "public" -> Res.string.moment_share_public
            else -> Res.string.moment_share_private
        }
        SriSuButton(if(label==Res.string.moment_share_private) "Share with $partner" else stringResource(label),
            onShare, Modifier.fillMaxWidth().heightIn(min = space.touchTarget).testTag("moment-share"),
            enabled = state.photos.isNotEmpty() && !state.loading && !state.busy && !picking, size = SriSuButtonSize.Large,
            textStyle = MaterialTheme.typography.labelLarge.copy(textAlign = TextAlign.Center))
    }
}

/** Translucent dark circle used for media chrome (close, reorder, add). */
@Composable internal fun MomentChromeButton(icon: ImageVector,description: String,onClick: ()->Unit,modifier: Modifier=Modifier,enabled: Boolean=true) {
    val colors=MaterialTheme.colorScheme
    IconButton(onClick=onClick,enabled=enabled,modifier=modifier,colors=IconButtonDefaults.iconButtonColors(
        containerColor=colors.mediaBackground.copy(alpha=MomentTokens.chromeAlpha),contentColor=colors.onMedia,
        disabledContainerColor=colors.mediaBackground.copy(alpha=MomentTokens.trackAlpha),disabledContentColor=colors.onMedia.copy(alpha=MomentTokens.trackAlpha))) {
        Icon(icon,description)
    }
}

private const val MAX_PHOTOS=5
