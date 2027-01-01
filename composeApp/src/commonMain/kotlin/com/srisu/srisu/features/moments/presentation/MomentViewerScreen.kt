package com.srisu.srisu.features.moments.presentation

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.srisu.srisu.components.DraftOutlinedTextField
import com.srisu.srisu.features.moments.data.MomentReference
import com.srisu.srisu.theme.*
import com.srisu.srisu.navigation.CoupleAccess
import com.srisu.srisu.navigation.CoupleAccessCoordinator
import org.koin.compose.koinInject
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import srisu.composeapp.generated.resources.*
import kotlin.time.Instant

@Composable fun MomentViewerScreen(momentId: Long?,coupleId: Long?,creatorId: Long?,onBack: ()->Unit,
    onReply: (MomentReference)->Unit, vm: MomentViewerViewModel=koinViewModel(), onProfile: ((Long)->Unit)?=null, appreciate:Boolean=false,
    discover: Boolean = false) {
    val state by vm.state.collectAsStateWithLifecycle()
    val notificationOwner=remember { Any() }
    if (LocalDiscoverSelected.current) DisposableEffect(state.moment?.id) {
        state.moment?.let { com.srisu.srisu.features.notifications.NotificationVisibility.show(notificationOwner,
            com.srisu.srisu.features.moments.navigation.MomentViewerDestination(it.id,it.couple)) }
        onDispose { com.srisu.srisu.features.notifications.NotificationVisibility.hide(notificationOwner) }
    }
    if (!discover) {
        LaunchedEffect(momentId,coupleId,creatorId) { vm.open(momentId,coupleId,creatorId) }
        MomentLifecycle(vm::active)
    }
    // A bounded visual bridge between authorized previews and fresh detail. Never use it for receipts.
    var transition by remember { mutableStateOf<ByteArray?>(null) }
    LaunchedEffect(transition,state.loading,state.imageLoading) {
        if (state.loading || state.imageLoading) kotlinx.coroutines.delay(650)
        transition=null
    }
    val slide: (Int,ByteArray?)->Unit = { offset,preview ->
        transition=preview
        vm.move(offset)
    }
    val paused = remember { mutableStateOf(true) }
    LaunchedEffect(state.unavailable,state.error) { if(state.unavailable!=null || state.error!=null) paused.value=true }
    val ownCouple=state.moment?.takeIf { it.canEdit && state.fresh }?.couple
    val partner by key(ownCouple) { produceState<com.srisu.srisu.features.moments.data.MomentPerson?>(null) {
        if(ownCouple!=null) value=vm.partner(ownCouple)
    } }
    var startWriting by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(appreciate) }
    Box(Modifier.fillMaxSize()) {
        if(state.moment?.let {it.visibility=="public" && !it.canReply && !it.canEdit}==true && onProfile!=null) {
            val access by koinInject<CoupleAccessCoordinator>().state.collectAsStateWithLifecycle()
            val linked=(access as? CoupleAccess.Ready)?.coupleId
            val names=com.srisu.srisu.core.identity.LocalPartnerNames.current
            val recipient=names.partnerId?.takeIf {linked!=null && names.coupleId==linked}?.let {
                com.srisu.srisu.features.moments.data.MomentPerson(it,names.canonicalName ?: "partner")
            }
            PublicMomentViewerContent(state,onBack,vm::refresh,vm::move,vm::presented,vm::videoPresented,
                vm::note,vm::sendNote,vm::loadNotes,vm::closeNotes,onProfile,vm::image,
                startWriting=startWriting && state.moment?.id==momentId,onStarted={startWriting=false},
                recipient=recipient,share=if(linked!=null) onReply else null,
                onSlide=slide,actions={ com.srisu.srisu.features.explore.presentation.PublicMomentActions(it) })
        } else MomentViewerContent(state,onBack,vm::refresh,vm::move,vm::presented,vm::react,vm::editCaption,vm::saveCaption,vm::delete,
            vm::note,vm::sendNote,onReply, onNotes=vm::loadNotes,onCloseNotes=vm::closeNotes,onNoteReply=vm::replyToNote,
            onSendNoteReply=vm::sendNoteReply,avatar=vm::image,onVideoPresented=vm::videoPresented,partner=partner,onSlide=slide,pausedState=paused)
        if (transition!=null && state.loading && state.unavailable==null && state.error==null) {
            MomentWash(transition) { .56f }
        }
    }
}

@OptIn(kotlin.time.ExperimentalTime::class, ExperimentalMaterial3Api::class)
@Composable internal fun MomentViewerContent(state: MomentViewerState,onBack: ()->Unit,onRetry: ()->Unit,
    onMove: (Int)->Unit,onPresented: ()->Unit,onReact: ()->Unit,onEdit: (String?)->Unit,onSave: ()->Unit,
    onDelete: ()->Unit,onNote: (String)->Unit,onSendNote: ()->Unit,onReply: (MomentReference)->Unit,
    onNotes: (Boolean)->Unit={},onCloseNotes: ()->Unit={},onNoteReply: (Long?,String)->Unit={_,_->},onSendNoteReply: ()->Unit={},
    avatar: suspend (String)->ByteArray? = { null }, onVideoPresented: (Long)->Unit = {},
    partner:com.srisu.srisu.features.moments.data.MomentPerson?=null,
    pausedState:MutableState<Boolean> = remember { mutableStateOf(true) },
    onSlide:((Int,ByteArray?)->Unit)?=null,onProfile:((Long)->Unit)?=null,writing:Boolean=false,canShare:Boolean=false,write:(()->Unit)?=null,actions:@Composable (Long)->Unit={}) {
    val colors=MaterialTheme.colorScheme
    val space=MaterialTheme.spacing
    val moment=state.moment
    if (LocalMomentPageMoving.current == null) MomentSystemBars(lightTop=false,lightBottom=false)
    var confirmDelete by remember(moment?.id) { mutableStateOf(false) }
    Surface(color=MomentPalette.night,contentColor=MomentPalette.white,modifier=Modifier.fillMaxSize()) {
        when {
            state.unavailable!=null || state.error!=null && !state.fresh ->
                MomentUnavailable(state.unavailable,state.error,onRetry,onBack)
            moment==null || !state.fresh -> Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                CircularProgressIndicator(Modifier.align(Alignment.Center),color=MomentPalette.white)
                IconButton(onClick=onBack,modifier=Modifier.align(Alignment.TopEnd)) { Icon(Icons.Outlined.Close,stringResource(Res.string.moment_close)) }
            }
            else -> Afterlight(state,moment,partner,avatar,onBack,onRetry,onMove,onSlide,onPresented,onVideoPresented,
                onReact,{onEdit(moment.caption)},{confirmDelete=true},onReply,{onNotes(false)},pausedState,onProfile,
                writing || confirmDelete || state.captionDraft!=null || state.notes!=null,write,actions,canShare) {
                MomentAppreciationField(state.note,state.noteSent,!state.busy,onNote,onSendNote)
            }
        }
    }
    if(onProfile==null && state.notes!=null && state.fresh) ModalBottomSheet(onDismissRequest=onCloseNotes) {
        androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().imePadding(),contentPadding=PaddingValues(space.gutter),verticalArrangement=Arrangement.spacedBy(space.medium)) {
            item {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(stringResource(Res.string.moment_appreciations),Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
                    IconButton(onCloseNotes) {Icon(Icons.Outlined.Close,"Close appreciations")}
                }
                Text("Only you two and the sender can read each thread.",style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
            }
            if(state.notesLoading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            state.error?.let {item {MomentError(it,{onNotes(false)})}}
            if(state.notes.isEmpty() && !state.notesLoading) item {Text(stringResource(Res.string.moment_notes_empty))}
            items(state.notes.size,key={state.notes[it].id}) {index->
                val note=state.notes[index]
                Column(verticalArrangement=Arrangement.spacedBy(space.small)) {
                    Text(note.message,style=MaterialTheme.typography.bodyLarge)
                    note.replies.forEach {Text(it.message,style=MaterialTheme.typography.bodyMedium,color=colors.onSurfaceVariant)}
                    if(moment?.canReply==true || moment?.canEdit==true) {
                        if(state.noteReplyId==note.id) {
                            DraftOutlinedTextField(state.noteReplyDraft,{onNoteReply(note.id,it)},label={Text(stringResource(Res.string.moment_note_reply_label))},modifier=Modifier.fillMaxWidth(),maxLines=4,maxLength=1000)
                            TextButton(onClick=onSendNoteReply,enabled=!state.busy && state.noteReplyDraft.isNotBlank()) {Text(stringResource(Res.string.moment_note_reply_send))}
                        } else TextButton(onClick={onNoteReply(note.id,"")}) {Text(stringResource(Res.string.moment_note_reply))}
                    }
                    HorizontalDivider()
                }
            }
            if(state.notesNext) item {TextButton(onClick={onNotes(true)},enabled=!state.notesLoading) {Text(stringResource(Res.string.moment_notes_more))}}
        }
    }
    if(confirmDelete) AlertDialog(onDismissRequest={confirmDelete=false},title={Text(stringResource(Res.string.moment_delete_title))},
        text={Text(stringResource(Res.string.moment_delete_body))},
        confirmButton={TextButton(onClick={confirmDelete=false;onDelete()}) {Text(stringResource(Res.string.moment_delete_confirm))}},
        dismissButton={TextButton(onClick={confirmDelete=false}) {Text(stringResource(Res.string.moment_cancel))}})
    if(state.captionDraft!=null) ModalBottomSheet(onDismissRequest={if(!state.busy) onEdit(null)}) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(space.gutter),verticalArrangement=Arrangement.spacedBy(space.medium)) {
            Text(stringResource(Res.string.moment_edit_caption),style=MaterialTheme.typography.titleLarge)
            OutlinedTextField(state.captionDraft,onEdit,modifier=Modifier.fillMaxWidth(),enabled=!state.busy,maxLines=5,label={Text(stringResource(Res.string.moment_caption_label))})
            state.error?.let {MomentError(it)}
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End) {
                TextButton(onClick={onEdit(null)},enabled=!state.busy) {Text(stringResource(Res.string.moment_cancel))}
                Button(onClick=onSave,enabled=!state.busy) {Text(stringResource(Res.string.moment_caption_save))}
            }
        }
    }
}

@Composable internal fun MomentUnavailable(reason: String?,error: String?,onRetry: ()->Unit,onBack: ()->Unit,modifier: Modifier=Modifier) {
    val space=MaterialTheme.spacing
    Column(modifier.fillMaxSize().safeDrawingPadding().padding(space.large),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally) {
        Icon(Icons.Outlined.ImageNotSupported,null,Modifier.size(space.huge))
        Spacer(Modifier.height(space.large))
        Text(stringResource(when(reason) { "expired"->Res.string.moment_expired;"deleted"->Res.string.moment_deleted;"empty"->Res.string.moment_empty;else->Res.string.moment_unavailable }),
            style=MaterialTheme.typography.headlineSmall,textAlign=TextAlign.Center)
        Spacer(Modifier.height(space.compact))
        Text(error ?: stringResource(if(reason=="expired") Res.string.moment_expired_body else Res.string.moment_unavailable_body),
            style=MaterialTheme.typography.bodyLarge,textAlign=TextAlign.Center)
        Spacer(Modifier.height(space.large))
        if(error!=null) Button(onClick=onRetry) {Text(stringResource(Res.string.moment_retry))}
        TextButton(onClick=onBack) {Text(stringResource(Res.string.moment_back),color=MaterialTheme.colorScheme.onMedia)}
    }
}

@Composable internal fun MomentAppreciationField(note: String,sent: Boolean,enabled: Boolean,onNote: (String)->Unit,onSend: ()->Unit,modifier: Modifier=Modifier) {
    val colors=MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(MaterialTheme.spacing.small)) {
        if(sent) Text(stringResource(Res.string.moment_appreciation_sent),style=MaterialTheme.typography.bodyMedium,color=colors.onMedia)
        OutlinedTextField(note,onNote,modifier=Modifier.fillMaxWidth(),shape=MaterialTheme.shapes.pill,maxLines=3,
            placeholder={Text(stringResource(Res.string.moment_appreciation_hint),color=colors.onMedia.copy(alpha=MomentTokens.mutedAlpha))},
            colors=OutlinedTextFieldDefaults.colors(focusedTextColor=colors.onMedia,unfocusedTextColor=colors.onMedia,
                focusedBorderColor=colors.onMedia,unfocusedBorderColor=colors.onMedia.copy(alpha=MomentTokens.mutedAlpha),cursorColor=colors.onMedia),
            trailingIcon={IconButton(onClick=onSend,enabled=enabled && note.isNotBlank()) {Icon(Icons.AutoMirrored.Outlined.Send,stringResource(Res.string.moment_appreciation_send),tint=colors.onMedia)}})
    }
}

@OptIn(kotlin.time.ExperimentalTime::class)
internal fun minutesBetween(from: String,to: String): Long? = runCatching { (Instant.parse(to)-Instant.parse(from)).inWholeMinutes.coerceAtLeast(0) }.getOrNull()

@Composable internal fun ageLabel(minutes: Long): String = when {
    minutes<1 -> stringResource(Res.string.moment_age_now)
    minutes<60 -> stringResource(Res.string.moment_age_minutes,minutes.toInt())
    else -> stringResource(Res.string.moment_age_hours,(minutes/60).toInt())
}
