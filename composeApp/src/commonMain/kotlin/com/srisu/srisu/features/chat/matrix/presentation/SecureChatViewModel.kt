@file:OptIn(kotlin.uuid.ExperimentalUuidApi::class)
package com.srisu.srisu.features.chat.matrix.presentation

import com.srisu.srisu.features.chat.matrix.*
import com.srisu.srisu.features.moments.data.*
import com.srisu.srisu.features.moments.presentation.MomentReferenceResolver
import com.srisu.srisu.core.data.remote.NetworkAPIResult
import com.srisu.srisu.features.couplechat.data.*
import com.srisu.srisu.features.couplechat.presentation.*
import com.srisu.srisu.core.session.SessionStorage
import kotlinx.coroutines.flow.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64
import kotlin.uuid.Uuid

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.srisu.srisu.features.chat.matrix.ChatPartnerIdentity
import com.srisu.srisu.features.chat.matrix.ChatPartnerSource
import com.srisu.srisu.features.chat.matrix.MatrixChatRepository
import com.srisu.srisu.features.chat.matrix.MatrixChatRoomOwner
import com.srisu.srisu.features.chat.matrix.MatrixChatRoomState
import com.srisu.srisu.features.chat.matrix.MatrixMessageDelivery
import com.srisu.srisu.features.chat.matrix.MATRIX_TEXT_MAX_PLAINTEXT_BYTES
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SecureChatViewModel(
    private val repository: MatrixChatRepository,
    private val partners: ChatPartnerSource? = null,
    private val storage: SessionStorage? = null,
    private val sessions: com.srisu.srisu.core.session.SessionCoordinator? = null,
    private val moments: MomentSource? = null,
    private val plans: com.srisu.srisu.features.plans.data.PlanSource? = null,
) : ViewModel() {
    /** Re-resolve only visible encrypted references. Never trust a title or an ID as proof of access. */
    internal fun ticket(ref: com.srisu.srisu.features.plans.data.PlanReference, room: String?, account: Long?) =
        flow<com.srisu.srisu.features.plans.data.Plan?> {
            val api = plans ?: return@flow
            val stamp = sessions?.stamp() ?: return@flow
            if (room == null || account == null || account != stamp.accountId) return@flow
            api.changes.collect {
                val plan = (api.get(ref.id) as? NetworkAPIResult.Success)?.response
                emit(plan?.takeIf { sessions.stamp() == stamp && it.id == ref.id && it.couple == ref.couple && it.roomId == room })
            }
        }

    val momentReferences = MomentReferenceResolver(moments, sessions, viewModelScope)
    private val pendingMoment = MutableStateFlow<MomentReference?>(null)
    val momentReply = pendingMoment.asStateFlow()
    private var routeMoment: MomentReference? = null
    val offeringPublicMoment get() = routeMoment?.publicShare == true
    fun setMomentReply(reference: MomentReference?) {
        pendingMoment.value=reference
        if(reference!=null) { local.update { it.copy(reply=null) } }
        saveUi()
    }
    fun openMomentReply(reference: MomentReference) {
        if(routeMoment==reference) return
        routeMoment=reference
        if (reference.publicShare) {
            routeDraft = "Can we do this together?"
            if (savedScope != null) applyRouteDraft()
        } else setMomentReply(reference)
    }
    private val _state = MutableStateFlow<MatrixChatRoomState?>(null)
    val state: StateFlow<MatrixChatRoomState?> = _state.asStateFlow()
    private val _partner = MutableStateFlow<ChatPartnerIdentity?>(null)
    /** Header identity; null while unknown, in which case the screen shows a neutral title. */
    val partner: StateFlow<ChatPartnerIdentity?> = _partner.asStateFlow()
    private val _messageInput = MutableStateFlow("")
    val messageInput: StateFlow<String> = _messageInput.asStateFlow()
    private val _composerValidationError = MutableStateFlow<String?>(null)
    val composerValidationError: StateFlow<String?> = _composerValidationError.asStateFlow()
    private var mediaNavigation = false
    fun coverWithMedia() { stopTyping(); mediaNavigation = true }
    fun destinationVisible(visible: Boolean) { if (!visible) stopTyping(); if(visible) mediaNavigation=false; momentReferences.active(visible) }
    fun leaveDestination() { if (!mediaNavigation) closeRoom() }
    fun returnFromMedia() { mediaNavigation = false; dismissMedia() }
    private var roomId: String? = null
    private var observer: Job? = null
    private var sendJob: Job? = null
    private var partnerJob: Job? = null
    private var roomOperation: Long = 0
    private val roomOwner = MatrixChatRoomOwner()


    private val thumbnails = linkedMapOf<String, String>()
    private val local = MutableStateFlow(ConversationState())
    internal val uiState: StateFlow<ConversationState> = combine(_state, _partner, _messageInput, local) { room, identity, draft, ui ->
        val roomState = room ?: MatrixChatRoomState(roomId.orEmpty())
        ui.copy(accountId = roomState.accountId, roomId = roomState.roomId, partnerName = identity?.name ?: "Your partner",
            openedMedia = ui.openedMedia.takeIf { roomState.availability is MatrixChatAvailability.Ready },
            draft = draft, loading = roomState.availability is MatrixChatAvailability.Loading,
            security = if (roomState.availability is MatrixChatAvailability.Ready) ConversationSecurity.READY else ConversationSecurity.SETTING_UP,
            messages = roomState.messages.map { it.toDisplay(roomState, thumbnails) }, hasOlder = roomState.hasOlder,
            uploadProgress = roomState.messages.mapNotNull { message -> message.uploadProgress?.let { message.id to it } }.toMap())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ConversationState())
    private val effects = MutableSharedFlow<RomanticEffect>(extraBufferCapacity = 1, onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST)
    internal val romanticEffects = effects.asSharedFlow()
    private val glowState = MutableStateFlow(GlowPrefs())
    internal val glow = glowState.asStateFlow()
    private val photoState = MutableStateFlow<androidx.compose.ui.graphics.ImageBitmap?>(null)
    internal val wallpaperPhoto = photoState.asStateFlow()

    // The personal photo never leaves memory. Revert to Pure on reopening.
    internal fun setWallpaperPhoto(photo: androidx.compose.ui.graphics.ImageBitmap?) {
        photoState.value = photo
        val current = glow.value
        if (photo != null || current.paper == ChatPaper.PHOTO)
            changeGlow(current.copy(paper = if (photo == null) ChatPaper.PURE else ChatPaper.PHOTO))
    }

    internal fun changeGlow(value: GlowPrefs) {
        val key = savedScope ?: return
        if (sessions != null && sessions.stamp() != savedStamp) return
        glowState.value = value
        val stored = if (value.paper == ChatPaper.PHOTO) value.copy(paper = ChatPaper.PURE) else value
        runCatching { storage?.saveSession(Json.encodeToString(GlowPrefs.serializer(), stored), "afterglow:$key") }
            .onFailure { mediaError("Couldn’t save chat appearance on this device.") }
    }

    internal fun replay(id: String, kind: GlowKind, manual: Boolean = true) {
        val room = _state.value ?: return
        if (room.availability !is MatrixChatAvailability.Ready || glow.value.mode == GlowMode.Off) return
        effects.tryEmit(RomanticEffect(room.accountId ?: return, room.roomId, id, RomanticIntensity.DEEP, kind, manual))
    }

    // A sheet hides the animation observer. Only a user-initiated preview may wait for it.
    internal suspend fun previewEffect(kind: GlowKind) {
        val operation = roomOperation
        kotlinx.coroutines.withTimeoutOrNull(1000L) {
            effects.subscriptionCount.first { it > 0 }
            if (roomOperation == operation) replay("preview", kind)
        }
    }

    internal fun usePhrase(text: String) {
        if (_edit.value == null && _draftOffer.value == null && _messageInput.value.isBlank()) updateMessageInput(text)
    }

    internal fun sendHug() {
        if (_edit.value != null || prepared != null || pendingMoment.value != null || local.value.reply != null ||
            _messageInput.value.isNotBlank() || sendJob?.isActive == true ||
            _state.value?.availability !is MatrixChatAvailability.Ready) return
        updateMessageInput("Sending you a hug 🤍")
        sendMessage()
    }

    private var arrivals = RomanticArrivalTracker()
    private val thumbnailJobs = mutableMapOf<String, Job>()
    private var mediaJob: Job? = null
    private var prepared: PreparedChatMedia? = null
    private var savedScope: String? = null
    private var savedStamp: com.srisu.srisu.core.session.SessionStamp? = null
    private var mediaGeneration = 0
    private var editedDuringOpening = false
    data class MessageEdit(val id: String, val text: String, val original: String, val saving: Boolean = false, val error: String? = null)
    private val _edit = MutableStateFlow<MessageEdit?>(null)
    val edit = _edit.asStateFlow()
    private val deletingIds = mutableSetOf<String>()
    private val thumbnailSlots = kotlinx.coroutines.sync.Semaphore(2)

    fun beginEdit(id: String) {
        val message = _state.value?.messages?.firstOrNull { it.id == id } ?: return
        if (!message.mine || message.deleted || message.unavailable || message.delivery != MatrixMessageDelivery.SENT ||
            message.attachment != null || message.planReference != null || message.challengeReference != null ||
            message.sparkReference != null || message.momentReference != null) return
        stopTyping()
        _edit.value = MessageEdit(id, message.body, message.body)
    }
    fun updateEdit(text: String) {
        _edit.update { it?.takeUnless { edit -> edit.saving }?.let { edit ->
            if (text.encodeToByteArray().size <= MATRIX_EDIT_MAX_PLAINTEXT_BYTES) edit.copy(text = text, error = null)
            else edit.copy(error = "This edit is too long.")
        } ?: it }
    }
    fun cancelEdit() { if (_edit.value?.saving != true) _edit.value = null }
    fun saveEdit() {
        val edit = _edit.value?.takeUnless { it.saving || it.text.isBlank() } ?: return
        val room = roomId ?: return
        val operation = roomOperation
        if (edit.text.trim() == edit.original) { _edit.value = null; return }
        _edit.value = edit.copy(saving = true, error = null)
        viewModelScope.launch {
            val result = repository.editMessage(room, edit.id, edit.text.trim())
            if (operation == roomOperation && _edit.value?.id == edit.id) {
                _edit.value = if (result.isSuccess) null else edit.copy(error = "Couldn’t save the edit. Your changes are still here.")
            }
        }
    }

    init {
        val sessionSource = sessions
        if (sessionSource != null) {
            var account = sessionSource.stamp().accountId
            viewModelScope.launch {
                sessionSource.state.collect { stamp ->
                    if (account != stamp.accountId) {
                        // Do not wait for repository logout/network cleanup to clear private UI bytes.
                        closeRoom()
                    } else if (savedStamp != null) {
                        // Same-account token renewal must not disable local draft persistence.
                        savedStamp = stamp
                    }
                    account = stamp.accountId
                }
            }
        }
    }

    private val _draftOffer = MutableStateFlow<String?>(null)
    val draftOffer = _draftOffer.asStateFlow()
    private var routeDraft: String? = null
    private var draftOffered = false
    fun offerFollowUp(key: String) {
        if (_draftOffer.value != null || _edit.value != null || !key.startsWith("duet:")) return
        draftOffered = false
        offerDraftPreset(key)
    }
    internal fun offerProfileDraft(text: String) {
        if (draftOffered || routeDraft != null || text.isBlank()) return
        routeDraft = text
        if (savedScope != null) applyRouteDraft()
    }

    fun offerDraftPreset(key: String?) {
        if (draftOffered || routeDraft != null) return
        routeDraft = when (key) {
            "thinking" -> "Thinking of you 👋"
            "coffee" -> "Coffee later? ☕"
            "miss" -> "Miss you 🌙"
            "ask" -> "Can I ask you something?"
            "birthday" -> "Happy birthday! ❤️"
            "anniversary" -> "Happy anniversary, love ❤️"
            "valentine" -> "Happy Valentine’s Day ❤️"
            "missToo" -> "Miss you too ❤️"
            "nudge" -> "What do you think about our plan?"
            else -> key?.takeIf { it.startsWith("duet:") }?.substringAfter(":")?.let { com.srisu.srisu.features.sparks.presentation.duetFollowUp(it) }
        }
        if (savedScope != null) applyRouteDraft()
    }
    private fun applyRouteDraft() {
        val text = routeDraft ?: return
        if (draftOffered) return
        draftOffered = true; routeDraft = null
        if (pendingMoment.value == routeMoment && routeMoment?.publicShare == true) return
        if (_messageInput.value.isBlank() && local.value.reply == null && pendingMoment.value == null) {
            pendingMoment.value = routeMoment?.takeIf { it.publicShare }
            _messageInput.value = text
            saveUi()
        }
        else _draftOffer.value = text
    }
    /** null cancels; false appends; true replaces only after an explicit choice. */
    fun resolveDraftOffer(replace: Boolean?) {
        val offered = _draftOffer.value ?: return
        if (replace == null) { _draftOffer.value = null; return }
        val text = if (replace) offered else _messageInput.value.trimEnd() + "\n" + offered
        if (text.encodeToByteArray().size > MATRIX_TEXT_MAX_PLAINTEXT_BYTES) {
            _composerValidationError.value = "The combined draft is too long. Keep your draft or replace it."; return
        }
        _draftOffer.value = null
        if (replace || routeMoment?.publicShare == true) {
            pendingMoment.value = routeMoment?.takeIf { it.publicShare }
            local.update { it.copy(reply = null) }
        }
        _messageInput.value = text
        saveUi()
    }
    @Serializable private data class SavedUi(val draft: String = "", val reply: ChatQuote? = null, val theme: String = ChatThemePreset.DEFAULT.id, val moment: MomentReference? = null)
    private fun restoreUi(room: MatrixChatRoomState) {
        val key = room.accountId?.let { "chat-ui-v1:$it:${room.roomId}" } ?: return
        if (savedScope == key) return
        photoState.value = null
        savedScope = key
        savedStamp = sessions?.stamp()
        glowState.value = runCatching {
            storage?.getSession("afterglow:$key")?.let { Json.decodeFromString(GlowPrefs.serializer(), it) }
        }.getOrNull() ?: GlowPrefs()
        val saved = runCatching { storage?.getSession(key)?.let { Json.decodeFromString<SavedUi>(it) } }.getOrNull() ?: SavedUi()
        if (!editedDuringOpening) _messageInput.value = saved.draft
        if(routeMoment==null || routeMoment?.publicShare==true) pendingMoment.value=saved.moment
        local.update { it.copy(reply = saved.reply.takeIf {pendingMoment.value==null}, preferences = it.preferences.copy(chatTheme = saved.theme)) }
        if (editedDuringOpening) saveUi()
        applyRouteDraft()
    }
    private fun saveUi() {
        val key = savedScope ?: return
        if (sessions != null && sessions.stamp() != savedStamp) return
        runCatching { storage?.saveSession(Json.encodeToString(SavedUi(_messageInput.value, local.value.reply, local.value.preferences.chatTheme, pendingMoment.value)), key) }
            .onFailure { _composerValidationError.value = "Couldn’t save this draft on your device." }
    }
    fun chatTheme(id: String) { local.update { it.copy(preferences = it.preferences.copy(chatTheme = ChatThemePreset.fromId(id).id)) }; saveUi() }
    fun setReply(id: String?) {
        if(id!=null) pendingMoment.value=null
        local.update { ui -> ui.copy(reply = id?.let { target -> uiState.value.messages.firstOrNull { it.id == target }?.let { message ->
            ChatQuote(target, message.authorId, when(val content = message.content) { is ChatContent.Text -> content.body; is ChatContent.Media -> content.caption.ifBlank { content.items.first().kind }
                is ChatContent.Spark -> content.body
                is ChatContent.Plan -> content.body
                is ChatContent.Challenge -> content.body
                else -> "Message" })
        } }) }; saveUi()
    }
    fun prepareAttachments(items: List<PreparedChatMedia>, sendWhenReady: Boolean = false) {
        if(pendingMoment.value!=null) return mediaError("Send your Moment reply as text, or cancel its context before attaching media.")
        val item = items.singleOrNull() ?: return mediaError("Choose one attachment per message.")
        val room = roomId ?: return
        prepared = item
        val id = Uuid.random().toString()
        val media = ChatMedia(AttachmentDescriptor(id, room, id), item.kind, item.mime, item.width, item.height, item.durationMs, item.thumbnail, item.waveform)
        local.update { it.copy(mediaDraft = MediaDraft(id, listOf(media)), error = null) }
        if (sendWhenReady) sendMessage()
    }
    fun removeDraftAttachment(id: String) { if (local.value.mediaDraft?.items?.any { it.descriptor.id == id } == true) { prepared = null; dismissMedia(); local.update { it.copy(mediaDraft = null) } } }
    fun mediaError(message: String) { local.update { it.copy(error = message) } }
    fun clearError() { local.update { it.copy(error = null) }; _composerValidationError.value = null }
    fun dismissMedia() { mediaGeneration++; mediaJob?.cancel(); mediaJob = null; local.update { it.copy(openedMedia = null, mediaRequest = null, mediaLoading = false, mediaRequestError = null) } }
    fun openDraftAttachment(id: String) {
        val draft = local.value.mediaDraft ?: return
        val media = draft.items.firstOrNull { it.descriptor.id == id } ?: return
        val bytes = prepared?.bytes ?: return
        dismissMedia(); local.update { it.copy(openedMedia = OpenedChatMedia(draft.messageId, media, bytes)) }
    }
    fun openAttachment(messageId: String, attachmentId: String) {
        val room = roomId ?: return
        val display = uiState.value.messages.firstOrNull { it.id == messageId } ?: return
        val media = (display.content as? ChatContent.Media)?.items?.firstOrNull { it.descriptor.id == attachmentId } ?: return
        dismissMedia(); val generation = mediaGeneration; val operation = roomOperation
        local.update { it.copy(mediaRequest = ChatMediaRequest(messageId, attachmentId, media.kind), mediaLoading = true) }
        mediaJob = viewModelScope.launch {
            val result = repository.attachment(room, messageId)
            if (operation != roomOperation || generation != mediaGeneration ||
                _state.value?.messages?.none { it.id == messageId && !it.deleted && !it.unavailable } != false) return@launch
            local.update { it.copy(mediaLoading = false, openedMedia = result.getOrNull()?.let { bytes -> OpenedChatMedia(messageId, media, bytes) },
                mediaRequestError = if (result.isFailure) "Couldn’t open this attachment. Tap to retry." else null) }
        }
    }
    fun loadThumbnail(id: String) {
        if (id in thumbnails || id in thumbnailJobs || _state.value?.availability !is MatrixChatAvailability.Ready) return
        val room = roomId ?: return; val operation = roomOperation
        val job = viewModelScope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            try {
                thumbnailSlots.acquire()
                try {
                    val bytes = repository.attachment(room, id, thumbnail = true).getOrNull() ?: return@launch
                    val preview = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { preparePrivateThumbnail(bytes) } ?: return@launch
                    if (operation != roomOperation || _state.value?.messages?.none { it.id == id && !it.deleted && !it.unavailable } != false) return@launch
                    val encoded = Base64.encode(preview)
                    while (thumbnails.isNotEmpty() && (thumbnails.size >= 24 || thumbnails.values.sumOf { it.length } + encoded.length > 6 * 1024 * 1024))
                        thumbnails.remove(thumbnails.keys.first())
                    thumbnails[id] = encoded
                    local.update { it.copy(offlineMedia = thumbnails.keys.toSet()) }
                } finally { thumbnailSlots.release() }
            } finally { if (operation == roomOperation) thumbnailJobs.remove(id) }
        }
        thumbnailJobs[id] = job
        job.start()
    }
    fun react(id: String, emoji: String?) {
        val operation = roomOperation
        richAction { room ->
            repository.react(room, id, emoji).onSuccess {
                if (operation == roomOperation && emoji == "❤️") replay(id, GlowKind.LOVE, manual = false)
            }
        }
    }
    fun deleteMessage(id: String) {
        val room = roomId ?: return
        val operation = roomOperation
        if (!deletingIds.add(id)) return
        viewModelScope.launch {
            try {
                val result = repository.deleteMessage(room, id)
                if (operation == roomOperation && result.isFailure) mediaError("Couldn’t delete the message. Please try again.")
            } finally { if (operation == roomOperation) deletingIds.remove(id) }
        }
    }
    private fun richAction(action: suspend (String) -> Result<Unit>) {
        val room = roomId ?: return; val operation = roomOperation
        viewModelScope.launch { val result = action(room); if (operation == roomOperation && result.isFailure) mediaError("That change wasn’t saved. Please try again.") }
    }
    fun loadOlder() { roomId?.let(repository::loadOlder) }
    fun markVisible(id: String) { val room = roomId ?: return; viewModelScope.launch { repository.markRead(room, id) } }

    fun openRoom(value: String) {
        if (roomId == value && observer?.isActive == true) return
        saveUi()
        dismissMedia()
        thumbnailJobs.values.forEach { it.cancel() }; thumbnailJobs.clear(); thumbnails.clear()
        photoState.value = null; glowState.value = GlowPrefs()
        prepared = null; savedScope = null; arrivals = RomanticArrivalTracker(); local.value = ConversationState()
        _edit.value = null; deletingIds.clear()
        val operation = ++roomOperation
        sendJob?.cancel()
        sendJob = null
        roomId?.let { repository.closeRoom(it, roomOwner) }
        observer?.cancel()
        _messageInput.value = ""
        editedDuringOpening = false
        _composerValidationError.value = null
        _state.value = null
        partnerJob?.cancel()
        _partner.value = null
        roomId = value
        observer = viewModelScope.launch {
            repository.observeRoom(value).collect {
                if (roomId == value && roomOperation == operation) {
                    restoreUi(it)
                    val quote = local.value.reply
                    if (quote != null && it.messages.any { message -> message.id == quote.messageId && (message.deleted || message.unavailable) }) {
                        local.update { ui -> ui.copy(reply = quote.copy(preview = "Original message unavailable")) }
                        saveUi()
                    }
                    _state.value = it
                    val unavailable = it.messages.filter { message -> message.deleted || message.unavailable }.map { message -> message.id }.toSet()
                    unavailable.forEach { id -> thumbnails.remove(id); thumbnailJobs.remove(id)?.cancel() }
                    if (local.value.mediaRequest?.messageId in unavailable || local.value.openedMedia?.messageId in unavailable ||
                        it.availability !is MatrixChatAvailability.Ready) dismissMedia()
                    if (_edit.value?.id in unavailable) { _edit.value = null; mediaError("This message is no longer available to edit.") }
                    local.update { ui -> ui.copy(offlineMedia = thumbnails.keys.toSet()) }
                    arrivals.accept(it, glow.value).lastOrNull()?.let(effects::tryEmit)
                }
            }
        }
        repository.openRoom(value, roomOwner)
        loadPartner(value, operation)
    }

    private fun loadPartner(room: String, operation: Long) {
        val source = partners ?: return
        partnerJob = viewModelScope.launch {
            val identity = try {
                source.partnerFor(room)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // The header falls back to a neutral title; chat availability is unaffected.
                null
            }
            if (roomId == room && roomOperation == operation) _partner.value = identity
        }
    }

    fun stopTyping() { roomId?.let { repository.setTyping(it, roomOwner, false) } }
    fun composerFocusChanged(focused: Boolean) { if (!focused) stopTyping() }

    fun updateMessageInput(value: String) {
        if (value.encodeToByteArray().size <= MATRIX_TEXT_MAX_PLAINTEXT_BYTES) {
            if (_messageInput.value != value) roomId?.let { repository.setTyping(it, roomOwner, value.isNotBlank()) }
            editedDuringOpening = true
            _messageInput.value = value
            _composerValidationError.value = null
            saveUi()
        } else {
            _composerValidationError.value = "Message is too long."
        }
    }

    fun sendMessage() {
        if (sendJob?.isActive == true) return
        val activeRoom = roomId ?: return
        val operation = roomOperation
        val body = _messageInput.value.trim()
        val media = prepared
        val reply = local.value.reply
        val moment = pendingMoment.value
        if (body.isEmpty() && media == null) return
        stopTyping()
        sendJob = viewModelScope.launch {
            val result = when {
                moment != null -> {
                    val result=moments?.get(moment.id)
                    val eligible=(result as? NetworkAPIResult.Success)?.response
                    if(roomId!=activeRoom || roomOperation!=operation) return@launch
                    if (pendingMoment.value != moment) return@launch
                    if (eligible == null || !moment.matches(eligible) || !runCatching {
                        kotlin.time.Instant.parse(eligible.expiresAt) > kotlin.time.Instant.parse(eligible.serverTime)
                    }.getOrDefault(false)) {
                        _composerValidationError.value="This Moment is no longer available. Cancel its context to send your text on its own."
                        return@launch
                    }
                    repository.sendMomentReply(activeRoom,body,moment)
                }
                media != null -> repository.sendMedia(activeRoom, media, body, reply?.messageId)
                reply != null -> repository.sendReply(activeRoom, body, reply.messageId)
                else -> repository.sendText(activeRoom, body)
            }
            if (roomId == activeRoom && roomOperation == operation) {
                if (result.isSuccess) {
                    if (_messageInput.value.trim() == body) _messageInput.value = ""
                    if (prepared === media) { prepared = null; local.update { it.copy(mediaDraft = null) } }
                    if (local.value.reply == reply) local.update { it.copy(reply = null) }
                    if(pendingMoment.value==moment) pendingMoment.value=null
                    saveUi()
                } else _composerValidationError.value = "Message was not sent. Your draft is still here."
            }
        }
    }

    fun retry() {
        roomId?.let { repository.retryRoom(it, roomOwner) }
    }

    fun retryMessage(transactionId: String) {
        val activeRoom = roomId ?: return
        val operation = roomOperation
        viewModelScope.launch {
            val result = repository.retryMessage(activeRoom, transactionId)
            if (roomId == activeRoom && roomOperation == operation) {
                _composerValidationError.value = result.fold(
                    onSuccess = { null },
                    onFailure = { "Message retry failed. Try again." },
                )
            }
        }
    }

    fun retryFailedMessages() {
        _state.value?.messages.orEmpty()
            .filter { it.delivery == MatrixMessageDelivery.FAILED }
            .mapNotNull { it.retryTransactionId }
            .forEach(::retryMessage)
    }

    fun retryFailedChanges() { _state.value?.failedChangeIds.orEmpty().forEach(::retryMessage) }

    fun closeRoom() {
        saveUi(); dismissMedia(); _draftOffer.value = null; routeDraft = null; momentReferences.clear(); pendingMoment.value=null; routeMoment=null
        thumbnailJobs.values.forEach { it.cancel() }; thumbnailJobs.clear(); thumbnails.clear()
        photoState.value = null; glowState.value = GlowPrefs()
        prepared = null; savedScope = null; local.value = ConversationState()
        _edit.value = null; deletingIds.clear()
        roomOperation += 1
        sendJob?.cancel()
        sendJob = null
        observer?.cancel()
        observer = null
        partnerJob?.cancel()
        partnerJob = null
        _partner.value = null
        roomId?.let { repository.closeRoom(it, roomOwner) }
        roomId = null
        _messageInput.value = ""
        _composerValidationError.value = null
        _state.value = null
    }

    override fun onCleared() {
        closeRoom()
        super.onCleared()
    }
}
