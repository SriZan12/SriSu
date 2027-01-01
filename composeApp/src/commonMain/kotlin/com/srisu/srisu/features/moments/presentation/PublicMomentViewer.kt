package com.srisu.srisu.features.moments.presentation

import androidx.compose.foundation.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.srisu.srisu.components.DraftOutlinedTextField
import com.srisu.srisu.features.moments.data.*
import com.srisu.srisu.theme.*

/** Public visitor chrome. Media, authorization, expiry and notes still use the shared Moment VM. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable internal fun PublicMomentViewerContent(state:MomentViewerState,onBack:()->Unit,onRetry:()->Unit,onMove:(Int)->Unit,
    onPresented:()->Unit,onVideoPresented:(Long)->Unit,onNote:(String)->Unit,onSendNote:()->Unit,onNotes:(Boolean)->Unit,onCloseNotes:()->Unit,
    onProfile:(Long)->Unit,avatar:suspend(String)->ByteArray?,onSlide:((Int,ByteArray?)->Unit)?=null,
    recipient:MomentPerson?=null,share:((MomentReference)->Unit)?=null,
    startWriting:Boolean=false,onStarted:()->Unit={},actions:@Composable (Long)->Unit={}) {
    val moment=state.moment ?: return
    val colors=MaterialTheme.colorScheme;val space=MaterialTheme.spacing
    var foreground by remember {mutableStateOf(true)}
    MomentLifecycle {foreground=it}
    var writing by remember(moment.id) { mutableStateOf(false) }
    LaunchedEffect(startWriting,state.fresh,foreground) {
        if(startWriting && state.fresh && foreground) { writing=true;onStarted() }
    }
    LaunchedEffect(state.fresh,foreground,state.noteSent) {
        if(!state.fresh || !foreground || state.noteSent) writing=false
    }
    if(state.fresh && foreground) {
        MomentViewerContent(state,onBack,onRetry,onMove,onPresented,{},{},{},{},onNote,onSendNote,share ?: {},partner=recipient,canShare=share!=null,
            onNotes=onNotes,onCloseNotes=onCloseNotes,avatar=avatar,onVideoPresented=onVideoPresented,
            onProfile=onProfile,onSlide=onSlide,writing=writing,write={writing=true},actions=actions)
    } else {
        Column(Modifier.fillMaxSize().safeDrawingPadding(),horizontalAlignment=Alignment.CenterHorizontally,
            verticalArrangement=Arrangement.Center) {
            if(state.loading) CircularProgressIndicator()
            state.error?.let {MomentError(it,onRetry)}
            if(state.unavailable!=null) Text("This Moment is no longer available")
            TextButton(onClick=onBack) {Text("Back to couples")}
        }
    }
    if(writing && state.fresh && foreground) ModalBottomSheet(onDismissRequest={writing=false},
        sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(space.gutter),verticalArrangement=Arrangement.spacedBy(space.compact)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text("A private appreciation",Modifier.weight(1f),style=ExploreTokens.subhead)
                IconButton({writing=false}) {Icon(Icons.Outlined.Close,"Close note")}
            }
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                state.bytes?.let { MomentImage(it,null,Modifier.size(54.dp).clip(MaterialTheme.shapes.medium)) }
                Column {
                    Text(moment.publicCouple?.name ?: moment.creator.name,style=MaterialTheme.typography.titleSmall)
                    Text("Only you and this couple can read this.",style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
                }
            }
            DraftOutlinedTextField(state.note,onNote,modifier=Modifier.fillMaxWidth().heightIn(min=110.dp),label={Text("Leave a little note")},maxLines=5,enabled=!state.busy)
            state.error?.let {MomentError(it)}
            Button(onClick=onSendNote,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp),enabled=!state.busy && state.note.isNotBlank()) {Text(if(state.busy) "Sending…" else "Send appreciation")}
            FilledTonalButton({writing=false;onNotes(false)},colors=ButtonDefaults.filledTonalButtonColors(
                containerColor=colors.surfaceContainerHigh,contentColor=colors.onSurface),modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)) {Text("Your appreciations")}
        }
    }
    if(state.notes!=null && state.fresh && foreground) ModalBottomSheet(onDismissRequest=onCloseNotes,
        sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
        androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth(),contentPadding=PaddingValues(space.gutter),verticalArrangement=Arrangement.spacedBy(space.medium)) {
            item {Text("Your appreciations",style=MaterialTheme.typography.titleMedium)}
            if(state.notesLoading) item {LinearProgressIndicator(Modifier.fillMaxWidth())}
            state.error?.let {item {MomentError(it,{onNotes(false)})}}
            if(state.notes.isEmpty() && !state.notesLoading) item {Text("No notes yet. Send a little appreciation.",style=MaterialTheme.typography.bodyMedium)}
            items(state.notes.size,key={state.notes[it].id}) {index->
                val note=state.notes[index]
                Column(verticalArrangement=Arrangement.spacedBy(space.small)) {
                    Text(note.message,style=MaterialTheme.typography.bodyMedium)
                    note.replies.forEach {Text(it.message,style=MaterialTheme.typography.bodyMedium,color=colors.onSurfaceVariant)}
                    HorizontalDivider()
                }
            }
            item { Button({onCloseNotes();writing=true},Modifier.fillMaxWidth()) {Text("Write a note")} }
            if(state.notesNext) item {TextButton(onClick={onNotes(true)},enabled=!state.notesLoading) {Text("More notes")}}
        }
    }
}
