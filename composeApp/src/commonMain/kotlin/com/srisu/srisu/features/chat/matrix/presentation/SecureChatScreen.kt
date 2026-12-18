@file:OptIn(kotlinx.coroutines.FlowPreview::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
package com.srisu.srisu.features.chat.matrix.presentation

import com.srisu.srisu.core.identity.partnerDisplayName

import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.CalendarMonth
import com.srisu.srisu.theme.planner

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.*
import com.srisu.srisu.features.couplechat.presentation.*
import com.srisu.srisu.features.couplechat.data.*
import com.srisu.srisu.theme.*
import kotlinx.coroutines.flow.*

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import com.srisu.srisu.features.chat.matrix.MatrixChatAvailability
import com.srisu.srisu.features.chat.matrix.MatrixChatMessage
import com.srisu.srisu.theme.ChatTokens
import com.srisu.srisu.theme.spacing
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import srisu.composeapp.generated.resources.Res
import srisu.composeapp.generated.resources.chat_offline
import srisu.composeapp.generated.resources.chat_secure_error
import srisu.composeapp.generated.resources.chat_secure_error_title
import srisu.composeapp.generated.resources.chat_secure_not_available
import srisu.composeapp.generated.resources.chat_secure_today
import srisu.composeapp.generated.resources.chat_secure_unavailable_title
import srisu.composeapp.generated.resources.chat_secure_yesterday
import kotlin.time.Clock
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.AutoAwesome

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SecureChatScreen(viewModel: SecureChatViewModel, onBack: () -> Unit,
    onOpenPlans: (Long?)->Unit = {},
    onOpenChallenges: (String?)->Unit = {},
    onOpenSparks: (String?)->Unit = {},
    onOpenMoment: (com.srisu.srisu.features.moments.data.MomentReference)->Unit = {},
    onOpenMedia: (String, Boolean) -> Unit = { _, _ -> }, initialMessageId: String? = null) {
    val state by viewModel.state.collectAsState()
    val momentReply by viewModel.momentReply.collectAsState()
    com.srisu.srisu.features.moments.presentation.MomentLifecycle(viewModel::destinationVisible)
    val rawUi by viewModel.uiState.collectAsState()
    val validationError by viewModel.composerValidationError.collectAsState()
    val rawPartner by viewModel.partner.collectAsState()
    val partner = rawPartner?.let { it.copy(name = partnerDisplayName(it.userId, it.name)) }
    val ui = rawUi.copy(partnerName = partner?.name ?: rawUi.partnerName)
    val availability = state?.availability ?: MatrixChatAvailability.Loading
    val ready = availability is MatrixChatAvailability.Ready
    var appearance by rememberSaveable { mutableStateOf(false) }
    var attachments by remember { mutableStateOf(false) }
    var selected by remember(ui.accountId, ui.roomId) { mutableStateOf<String?>(null) }
    var deleting by remember(ui.accountId, ui.roomId) { mutableStateOf<String?>(null) }
    var jump by rememberSaveable { mutableStateOf(initialMessageId) }
    val draftOffer by viewModel.draftOffer.collectAsState()
    val media = rememberChatMediaController(viewModel)
    val copy = rememberCopyPrivateText()
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val edit by viewModel.edit.collectAsState()
    androidx.compose.ui.backhandler.BackHandler(enabled = edit != null) { viewModel.cancelEdit() }
    ProtectConversation()
    PrivateChatClipboard {
        SriSuChatTheme(ChatThemePreset.fromId(ui.preferences.chatTheme)) {
            if (draftOffer != null) AlertDialog(onDismissRequest = { viewModel.resolveDraftOffer(null) },
                title = { Text("Keep your saved draft?") }, text = { Text(if(viewModel.offeringPublicMoment) "Adding or replacing will attach the public Moment instead of any previous reply." else "Add the new message to your saved draft, or replace the draft and its reply context.") },
                confirmButton = { TextButton(onClick = { viewModel.resolveDraftOffer(false) }) { Text("Add to draft") } },
                dismissButton = { Row {
                    TextButton(onClick = { viewModel.resolveDraftOffer(null) }) { Text("Keep draft") }
                    TextButton(onClick = { viewModel.resolveDraftOffer(true) }) { Text("Replace") }
                } })
            Box(Modifier.fillMaxSize()) {
                Scaffold(topBar = { ChatHeader(partner, availability, { if (edit != null) viewModel.cancelEdit() else onBack() }, presence = state?.partnerPresence ?: com.srisu.srisu.features.chat.matrix.MatrixPartnerPresence.UNKNOWN) { viewModel.stopTyping(); keyboard?.hide(); appearance = true } },
                    containerColor = MaterialTheme.colorScheme.background) { padding ->
                    Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
                        (availability as? MatrixChatAvailability.Offline)?.let { ChatOfflineBanner(it.message, viewModel::retry) }
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            when {
                                availability is MatrixChatAvailability.Error -> ChatStatusState(
                                    stringResource(Res.string.chat_secure_error_title), availability.message,
                                    icon = painterResource(Res.drawable.chat_offline), action = viewModel::retry, modifier = Modifier.fillMaxSize())
                                availability is MatrixChatAvailability.Unavailable -> ChatStatusState(
                                    stringResource(Res.string.chat_secure_unavailable_title), availability.message,
                                    vector = Icons.Filled.Lock, modifier = Modifier.fillMaxSize())
                                availability is MatrixChatAvailability.Loading -> ChatLoadingState(Modifier.fillMaxSize())
                                state?.messages.isNullOrEmpty() && state?.partnerTyping != true -> ConversationEmpty(true, {}, viewModel::updateMessageInput, Modifier.fillMaxSize(), composing = ui.draft.isNotBlank())
                                else -> ChatTimelineList(state!!.messages, viewModel, ui, media, partner, partnerTyping = ready && state?.partnerTyping == true,
                                    onOpenPlans = onOpenPlans, onOpenChallenges = onOpenChallenges, onOpenSparks = onOpenSparks, onOpenMoment = onOpenMoment, onMenu = { selected = it }, jump = jump, onJump = { jump = it },
                                    onMedia = { id -> keyboard?.hide(); media.handoffToViewer(); viewModel.coverWithMedia(); onOpenMedia(id, false) })
                            }
                        }
                        (validationError ?: ui.error)?.let { error ->
                            Row(Modifier.fillMaxWidth().padding(horizontal = MaterialTheme.spacing.medium), verticalAlignment = Alignment.CenterVertically) {
                                Text(error, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                TextButton(onClick = viewModel::clearError) { Text("Dismiss") }
                            }
                        }
                        if (state?.failedChangeIds?.isNotEmpty() == true) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = MaterialTheme.spacing.medium), verticalAlignment = Alignment.CenterVertically) {
                                Text("A message change wasn’t saved.", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                TextButton(onClick = viewModel::retryFailedChanges, enabled = ready) { Text("Retry") }
                            }
                        }
                        momentReply?.takeIf { edit == null }?.let { reference ->
                            Row(Modifier.fillMaxWidth().padding(horizontal=MaterialTheme.spacing.gutter), verticalAlignment=Alignment.CenterVertically) {
                                Text(if(reference.publicShare) "Sharing a public Moment" else "Replying to a Moment",Modifier.weight(1f),style=MaterialTheme.typography.labelLarge)
                                TextButton(onClick={viewModel.setMomentReply(null)}) { Text("Cancel") }
                            }
                        }
                        edit?.error?.let { Text(it, Modifier.padding(horizontal = MaterialTheme.spacing.gutter), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                        val composerUi = if (edit != null) ui.copy(draft = edit!!.text, reply = null, mediaDraft = null) else ui
                        ConversationComposer(composerUi, inputEnabled = selected == null && !appearance && !attachments && edit?.saving != true,
                            editId = edit?.id, onCancelEdit = viewModel::cancelEdit,
                            busy = !ready || media.preparing || state?.sending == true || edit?.saving == true, recording = media.recording,
                            onDraft = { if (edit != null) viewModel.updateEdit(it) else viewModel.updateMessageInput(it) },
                            onSend = { if (edit != null) viewModel.saveEdit() else viewModel.sendMessage() },
                            onAttach = { viewModel.stopTyping(); keyboard?.hide(); attachments = true }, onCancelReply = { viewModel.setReply(null) },
                            voice = { VoiceRecordControl(media, ready && !media.preparing) }, onFocusChanged = viewModel::composerFocusChanged) {
                            if (media.recording) RecordingPanel(media)
                            if (media.preparing) { Text("Preparing attachment…", style = MaterialTheme.typography.bodySmall); LinearProgressIndicator(Modifier.fillMaxWidth()) }
                            if (edit == null) MediaDraftPreview(ui, viewModel, media) { id, _ ->
                                keyboard?.hide(); media.handoffToViewer(); viewModel.coverWithMedia(); onOpenMedia(id, true)
                            }
                        }
                    }
                }
                RomanticMessageOverlay(viewModel.romanticEffects, ui.accountId, ui.roomId,
                    ready && !appearance && !attachments && selected == null && !media.recording,
                    Modifier.matchParentSize().imePadding().safeDrawingPadding())
            }
        }
    }
    LaunchedEffect(media.recording) { if (media.recording) viewModel.stopTyping() }
    if (appearance) ChatAppearanceSheet(ui.preferences.chatTheme, { viewModel.chatTheme(it); appearance = false }, { appearance = false })
    if (attachments) SriSuChatTheme(ChatThemePreset.fromId(ui.preferences.chatTheme)) {
        ChatAttachmentSheet(media, { attachments = false }, { onOpenSparks(null) }, { onOpenChallenges(null) }, { onOpenPlans(null) })
    }
    val message = ui.messages.firstOrNull { it.id == selected }
    LaunchedEffect(selected) { if (selected != null) { viewModel.stopTyping(); focusManager.clearFocus(force = true); keyboard?.hide() } }
    SriSuChatTheme(ChatThemePreset.fromId(ui.preferences.chatTheme)) {
        if (message != null) ChatMessageActionsSheet(message, ui.accountId, ready,
            onDismiss = { selected = null },
            onReact = { viewModel.react(message.id, it); selected = null },
            onReply = { viewModel.setReply(message.id); selected = null },
            onEdit = { if (media.recording || media.preparing) viewModel.mediaError("Finish or cancel your recording before editing a message.")
                else viewModel.beginEdit(message.id); selected = null },
            onDelete = { deleting = message.id; selected = null },
            onCopy = { copy(it); selected = null })
        deleting?.let { id -> AlertDialog(onDismissRequest = { deleting = null }, title = { Text("Delete for everyone?") },
            text = { Text("This replaces the message with a deletion notice. Exported copies cannot be erased.") },
            confirmButton = { TextButton(onClick = { viewModel.deleteMessage(id); deleting = null }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } }) }
    }
}

@Composable
private fun ChatTimelineList(messages: List<MatrixChatMessage>, viewModel: SecureChatViewModel,
    ui: ConversationState, media: ChatMediaController, partner: com.srisu.srisu.features.chat.matrix.ChatPartnerIdentity?,
    partnerTyping: Boolean,
    onOpenPlans: (Long?)->Unit = {},
    onOpenChallenges: (String?)->Unit = {},
    onOpenSparks: (String?)->Unit = {},
    onOpenMoment: (com.srisu.srisu.features.moments.data.MomentReference)->Unit, onMenu: (String) -> Unit, jump: String?, onJump: (String?) -> Unit, onMedia: (String) -> Unit) {
    val timeZone = remember { TimeZone.currentSystemDefault() }
    // Newest first, rendered bottom-up: the conversation anchors to the composer like other messengers.
    val items = remember(messages, timeZone, partnerTyping) {
        (if (partnerTyping) listOf(ChatTimelineItem.Typing) else emptyList()) + buildChatTimeline(messages, timeZone).asReversed()
    }
    val displayMessages = remember(ui.messages) { ui.messages.associateBy { it.id } }
    val today = remember(messages, timeZone) { Clock.System.now().toLocalDateTime(timeZone).date }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val motionEnabled = scope.coroutineContext[MotionDurationScale]?.scaleFactor != 0f
    val loadAlpha = rememberChatLoadAlpha(motionEnabled)
    val threshold = with(LocalDensity.current) { MaterialTheme.spacing.huge.roundToPx() }
    val atLatest by remember { derivedStateOf { listState.isNearLatest(threshold) } }
    var unseen by rememberSaveable { mutableIntStateOf(0) }
    var lastLatestKey by rememberSaveable { mutableStateOf<String?>(null) }

    val latest = items.firstOrNull { it is ChatTimelineItem.Message } as? ChatTimelineItem.Message
    // Read during composition, before the new item is laid out: was the reader following the conversation?
    val wasAtLatest = atLatest
    LaunchedEffect(latest?.key) {
        val key = latest?.key ?: return@LaunchedEffect
        val previous = lastLatestKey
        lastLatestKey = key
        if (previous == null || previous == key) return@LaunchedEffect
        if (shouldFollowNewMessage(latest.message, wasAtLatest)) {
            unseen = 0
            listState.animateScrollToItem(0)
        } else {
            unseen += items.asSequence()
                .takeWhile { it.key != previous }
                .count { it is ChatTimelineItem.Message && !it.message.mine }
        }
    }
    LaunchedEffect(partnerTyping) {
        if (partnerTyping && wasAtLatest) listState.animateScrollToItem(0)
    }
    LaunchedEffect(atLatest) { if (atLatest) unseen = 0 }

    LaunchedEffect(jump) {
        val index = items.indexOfFirst { it is ChatTimelineItem.Message && it.message.id == jump }
        if (index >= 0) { listState.animateScrollToItem(index); onJump(null) }
        else if (jump != null) { viewModel.mediaError("The original message is outside the loaded history."); onJump(null) }
    }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateFlow.collectAsState()
    LaunchedEffect(listState, lifecycleState, messages.lastOrNull()?.id, partnerTyping) {
        if (lifecycleState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.mapNotNull { visible -> (items.getOrNull(visible.index) as? ChatTimelineItem.Message)?.message }
                .firstOrNull { !it.mine && it.delivery == com.srisu.srisu.features.chat.matrix.MatrixMessageDelivery.SENT }?.id
        }.filterNotNull().distinctUntilChanged().debounce(500).collect(viewModel::markVisible)
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val gutter = if (maxWidth < 370.dp) PureChatTokens.smallGutter else PureChatTokens.gutter
        LazyColumn(
            state = listState,
            reverseLayout = true,
            verticalArrangement = Arrangement.Top,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                // Draw-phase reads avoid per-frame recomposition/layout and a full-list offscreen buffer.
                alpha = loadAlpha.value
                compositingStrategy = CompositingStrategy.ModulateAlpha
            },
            contentPadding = PaddingValues(
                start = gutter,
                end = gutter,
                top = 0.dp,
                bottom = 20.dp,
            ),
        ) {
            items(items, key = ChatTimelineItem::key, contentType = { it::class }) { item ->
                when (item) {
                    ChatTimelineItem.Typing -> PartnerTypingBubble(partner?.name ?: "Your partner", motionEnabled)
                    is ChatTimelineItem.DayHeader -> ChatDayHeader(
                        when (chatDayLabel(item.date, today)) {
                            ChatDayLabel.TODAY -> stringResource(Res.string.chat_secure_today)
                            ChatDayLabel.YESTERDAY -> stringResource(Res.string.chat_secure_yesterday)
                            ChatDayLabel.DATE -> remember(item.date, today) { formatChatDate(item.date, today) }
                        },
                    )
                    is ChatTimelineItem.Message -> {
                        val display = displayMessages[item.message.id]
                        if (display != null) {
                            if (item.message.attachment?.kind in setOf("photo", "video")) LaunchedEffect(item.message.id, item.message.delivery, ui.security) { viewModel.loadThumbnail(item.message.id) }
                            MessageBubble(display, item.message.mine, partner?.name ?: "Your partner", ui.accountId,
                                item.joinsPrevious, cardContent = {
                                    item.message.planReference?.let { reference ->
                                        TextButton(onClick = { onOpenPlans(reference.id) }, colors = ButtonDefaults.textButtonColors(contentColor = if (MaterialTheme.chatColors.pure) LocalContentColor.current else MaterialTheme.colorScheme.primary)) {
                                            Icon(Icons.Outlined.CalendarMonth, null, tint = if (MaterialTheme.chatColors.pure) LocalContentColor.current else MaterialTheme.colorScheme.planner)
                                            Spacer(Modifier.width(MaterialTheme.spacing.small)); Text("Open Plan")
                                        }
                                    }
                                    item.message.challengeReference?.let { reference ->
                                        TextButton(onClick = { onOpenChallenges(reference.id) }, colors = ButtonDefaults.textButtonColors(contentColor = if (MaterialTheme.chatColors.pure) LocalContentColor.current else MaterialTheme.colorScheme.primary)) {
                                            Icon(Icons.Outlined.WbSunny, null, tint = if (MaterialTheme.chatColors.pure) LocalContentColor.current else MaterialTheme.colorScheme.reminder)
                                            Spacer(Modifier.width(MaterialTheme.spacing.small)); Text("Open Challenge")
                                        }
                                    }
                                    item.message.sparkReference?.let { reference ->
                                        PureSparkCard(item.message.body) { onOpenSparks(reference.id) }
                                    }
                                    item.message.momentReference?.let { reference ->
                                        MomentChatReference(reference,viewModel,onOpenMoment)
                                    }
                                }, onMenu = { onMenu(display.id) }, onReply = { if (item.message.delivery == com.srisu.srisu.features.chat.matrix.MatrixMessageDelivery.SENT) viewModel.setReply(display.id) },
                                onOriginal = { onJump(it) }, onRetry = { item.message.retryTransactionId?.let(viewModel::retryMessage) },
                                onMedia = { onMedia(display.id) }, uploadProgress = item.message.uploadProgress, offlineMedia = emptySet(),
                                groupContinues = item.joinsNext, mediaRequest = ui.mediaRequest, mediaLoading = ui.mediaLoading, mediaError = ui.mediaRequestError,
                                modifier = chatMessageEntrance(motionEnabled),
                                avatar = partner?.let { { PartnerAvatar(it, ChatMessageLayout.avatarSize, MaterialTheme.typography.bodySmall) } },
                                voiceContent = { voice, modifier -> InlineVoiceMessage(display.id, voice, media,
                                    ui.mediaLoading && ui.mediaRequest?.messageId == display.id, ui.mediaRequestError.takeIf { ui.mediaRequest?.messageId == display.id }, modifier) })
                        }
                    }
                }
            }
            if (ui.hasOlder) item(key = "older") { TextButton(onClick = viewModel::loadOlder, modifier = Modifier.fillMaxWidth()) { Text("Load earlier messages") } }
        }
        AnimatedVisibility(
            visible = !atLatest,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = MaterialTheme.spacing.medium, bottom = MaterialTheme.spacing.medium),
        ) {
            JumpToLatestButton(unseen, onClick = { scope.launch { listState.animateScrollToItem(0) } })
        }
    }
}

private fun LazyListState.isNearLatest(thresholdPx: Int): Boolean =
    firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset <= thresholdPx

@Composable private fun MomentChatReference(reference: com.srisu.srisu.features.moments.data.MomentReference,
    vm: SecureChatViewModel, open: (com.srisu.srisu.features.moments.data.MomentReference)->Unit) {
    val status by remember(reference) { vm.momentReferences.observe(reference) }.collectAsState()
    DisposableEffect(reference) { vm.momentReferences.retain(reference); onDispose { vm.momentReferences.release(reference) } }
    val available=status==com.srisu.srisu.features.moments.presentation.MomentReferenceState.AVAILABLE
    val retry=status==com.srisu.srisu.features.moments.presentation.MomentReferenceState.RETRY
    TextButton(onClick={if(available) open(reference) else vm.momentReferences.refresh(reference)}, enabled=available || retry, colors = ButtonDefaults.textButtonColors(contentColor = if (MaterialTheme.chatColors.pure) LocalContentColor.current else MaterialTheme.colorScheme.primary)) {
        Icon(androidx.compose.material.icons.Icons.Outlined.Photo, null,Modifier.size(20.dp))
        Spacer(Modifier.width(MaterialTheme.spacing.small)); Text(status.label)
    }
}

/** The encrypted Matrix body is the real question; answer state is resolved by the existing Spark destination. */
@Composable private fun PureSparkCard(question: String, onOpen: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(15.dp), tint = MaterialTheme.chatColors.sparkInk)
            Text("A little Spark", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.chatColors.sparkInk)
        }
        Text(question, Modifier.padding(top = 8.dp, bottom = 11.dp), style = pureChatSerif())
        Row(Modifier.fillMaxWidth().heightIn(min = 32.dp).clickable(onClickLabel = "Open Spark", onClick = onOpen),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Open Spark", style = pureChatFooter(MaterialTheme.typography.bodySmall), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Icon(PureChatIcons.Open, null, Modifier.size(15.dp), tint = MaterialTheme.chatColors.metadata)
        }
    }
}
