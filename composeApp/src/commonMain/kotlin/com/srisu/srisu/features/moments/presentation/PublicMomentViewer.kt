package com.srisu.srisu.features.moments.presentation

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.*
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
    onProfile:(Long)->Unit,avatar:suspend(String)->ByteArray?,onSlide:((Int,ByteArray?)->Unit)?=null,actions:@Composable (Long)->Unit={}) {
    val moment=state.moment ?: return
    val colors=MaterialTheme.colorScheme;val space=MaterialTheme.spacing
    var foreground by remember {mutableStateOf(true)}
    MomentLifecycle {foreground=it}
    var writing by remember(moment.id) { mutableStateOf(false) }
    LaunchedEffect(state.fresh,foreground,state.noteSent) {
        if(!state.fresh || !foreground || state.noteSent) writing=false
    }
    if(state.fresh && foreground) {
        MomentViewerContent(state,onBack,onRetry,onMove,onPresented,{},{},{},{},onNote,onSendNote,{},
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
            Text("Send a little appreciation",style=MaterialTheme.typography.titleMedium)
            Text("Only this couple can see your note.",style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
            DraftOutlinedTextField(state.note,onNote,modifier=Modifier.fillMaxWidth(),label={Text("Your note")},maxLines=5,enabled=!state.busy)
            state.error?.let {MomentError(it)}
            Button(onClick=onSendNote,enabled=!state.busy && state.note.isNotBlank()) {Text(if(state.busy) "Sending…" else "Send appreciation")}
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
            if(state.notesNext) item {TextButton(onClick={onNotes(true)},enabled=!state.notesLoading) {Text("More notes")}}
        }
    }
}
