package com.srisu.srisu.features.sparks.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.srisu.srisu.core.data.remote.NetworkAPIResult
import com.srisu.srisu.core.session.SessionCoordinator
import com.srisu.srisu.features.chat.matrix.*
import com.srisu.srisu.features.sparks.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.serialization.json.Json
import kotlinx.datetime.TimeZone
import com.srisu.srisu.features.home.connection.domain.repository.ConnectionRepository
import kotlin.uuid.Uuid

internal class SparkRequestFailure(val status: Int?, message: String) : Exception(message)
internal fun <T> NetworkAPIResult<T?>.required(): T = when(this) {
    is NetworkAPIResult.Success -> response ?: throw SparkRequestFailure(null, "Duets could not be loaded. Please try again.")
    is NetworkAPIResult.Error -> throw SparkRequestFailure(failure.status, failure.message)
}

data class QuestionInvitation(val name: String, val incoming: Boolean)

data class SparkState(val home: SparkHome? = null, val session: SparkSession? = null,
    val account: Long? = null, val draft: SparkDraft = SparkDraft(), val answers: Map<Long, String> = emptyMap(),
    val loading: Boolean = true, val busy: Boolean = false, val fresh: Boolean = false,
    val secure: Boolean = false, val secureConnecting: Boolean = false, val secureMessage: String? = null,
    val error: String? = null, val keyError: Boolean = false,
    val recovery: SparkRecoveryUi = SparkRecoveryUi(), val backupPending: Boolean = false,
    val deck: Int = 0, val question: Int = 0, val startPending: Boolean = false,
    val daily: SparkDaily? = null, val dailyError: String? = null,
    val privateGuess: Int? = null,
    val invitation: QuestionInvitation? = null, val invitationError: Boolean = false) {
    val selectedDeck get() = home?.decks?.getOrNull(deck)
    val selectedQuestion get() = selectedDeck?.questions?.getOrNull(question)
    val canEdit get() = session?.open == true && session.submitted(account).not() && draft.envelope == null && !busy
}

@OptIn(kotlin.uuid.ExperimentalUuidApi::class)
class SparkViewModel(private val source: SparkSource, private val matrix: MatrixChatRepository,
    private val sessions: SessionCoordinator, private val connections: ConnectionRepository? = null) : ViewModel() {
    private val stamp = sessions.stamp()
    private val mutable = MutableStateFlow(SparkState(account = stamp.accountId))
    val state = mutable.asStateFlow()
    private val json = Json { ignoreUnknownKeys = true }
    private val owner = MatrixChatRoomOwner()
    private var started = false
    private var initialId: String? = null
    private var loadDaily = false
    private var room: String? = null
    private var work: Job? = null
    private var poll: Job? = null
    private var roomObserver: Job? = null
    private var decrypt: Job? = null
    private var visible = false
    private var recoveryWork: Job? = null
    private val intentKey get() = "spark-start:${stamp.accountId}"
    private fun guessKey(id: String) = "duet-guess:${stamp.accountId}:$id"
    private fun draftKey(id: String) = "spark-draft:${stamp.accountId}:$id"
    init {
        viewModelScope.launch { sessions.state.collect { if (it != stamp) {
            work?.cancel(); poll?.cancel(); decrypt?.cancel(); roomObserver?.cancel(); recoveryWork?.cancel()
            room?.let { id -> matrix.closeRoom(id, owner) }; room = null
            mutable.value = SparkState(loading = false, error = "Sign in again to open your Duets.")
        } } }
    }
    fun open(id: String?, daily: Boolean = false) {
        if (started) return
        started = true; initialId = id; loadDaily = daily && id == null; refresh()
    }
    fun visible(value: Boolean) {
        visible = value; poll?.cancel()
        if (!value) {
            decrypt?.cancel()
            recoveryWork?.cancel()
            clearPrivatePreview()
            mutable.update { it.copy(recovery = it.recovery.copy(key = "", confirmation = "", busy = false, creating = false)) }
            return
        }
        if (started) refresh()
        poll = viewModelScope.launch {
            while (isActive) {
                delay(if (state.value.session != null) 8_000 else 30_000)
                refresh(quiet = true)
            }
        }
    }
    // Never restore a sensitive prompt from a hidden screen before rechecking both opt-ins.
    private fun clearPrivatePreview() {
        val current = state.value
        if (current.session?.deck == INTIMACY) {
            initialId = current.session.id
            mutable.update { it.copy(session = null, draft = SparkDraft(), answers = emptyMap(), loading = true, fresh = false) }
        }
        if (current.home?.intimacy?.available == true) {
            mutable.update { it.copy(home = it.home?.copy(
                intimacy = current.home.intimacy.copy(available = false),
                active = it.home.active?.takeUnless { round -> round.deck == INTIMACY },
                decks = it.home.decks.filterNot { deck -> deck.id == INTIMACY },
                recent = it.home.recent.filterNot { round -> round.deck == INTIMACY }),
                daily = it.daily?.takeUnless { daily -> daily.session.deck == INTIMACY }) }
        }
    }
    fun refresh(quiet: Boolean = false) = runWork(showBusy = !quiet) {
        if (quiet && state.value.session != null && state.value.session?.deck != INTIMACY) {
            accept(source.get(state.value.session!!.id).required()); return@runWork
        }
        val home = source.duetHome().required(); sessions.ensureCurrent(stamp)
        if (state.value.home?.couple != null && state.value.home?.couple != home.couple) {
            decrypt?.cancel(); roomObserver?.cancel(); recoveryWork?.cancel()
            room?.let { matrix.closeRoom(it, owner) }; room = null
            mutable.value = SparkState(account = stamp.accountId, loading = false)
        }
        val pending = read<SparkStartIntent>(intentKey)?.takeIf { it.couple == home.couple }
        val intent = pending?.takeIf { candidate ->
            candidate.id != home.active?.id && home.recent.none { it.id == candidate.id } &&
                home.decks.any { deck -> deck.questions.any { it.id == candidate.question } }
        }
        if (pending != null && intent == null) save(intentKey, "")
        mutable.update { it.copy(home = home, startPending = intent != null && intent.id != home.active?.id, fresh = true, error = null,
            daily = it.daily?.takeIf { day -> day.session.couple == home.couple && (day.session.deck != INTIMACY || home.intimacy?.available == true) }) }
        // A destination without an ID is the catalogue, even with a Spark in progress.
        // Only an explicit card/session selection opens the private answer screen.
        val id = state.value.session?.id ?: initialId
        if (id != null) { accept(source.get(id).required()); initialId = null }
        else if (loadDaily && home.couple != null && home.unavailable == null) {
            when (val result = source.daily(home.couple, TimeZone.currentSystemDefault().id)) {
                is NetworkAPIResult.Success -> {
                    sessions.ensureCurrent(stamp)
                    mutable.update { it.copy(daily = result.response, dailyError = null) }
                }
                is NetworkAPIResult.Error -> {
                    if (result.failure.status in listOf(401, 403, 404)) result.required()
                    mutable.update { it.copy(dailyError = "Your daily question couldn’t refresh. Try again when you’re connected.") }
                }
            }
        }
        if (home.couple == null && connections != null) {
            try {
                val incoming = connections.getLoveRequests(20, 1).result.required().results.orEmpty().filterNotNull().firstOrNull { it.connectionStatus == "PENDING" }
                val outgoing = if (incoming == null) connections.getSentLoveRequests(20, 1).result.required().results.orEmpty().filterNotNull().firstOrNull { it.connectionStatus == "PENDING" } else null
                sessions.ensureCurrent(stamp)
                mutable.update { it.copy(invitation = (incoming ?: outgoing)?.let { request -> QuestionInvitation(request.receiver?.fullName?.takeIf(String::isNotBlank) ?: "Your partner", incoming != null) }, invitationError = false) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) {
                if ((failure as? SparkRequestFailure)?.status in listOf(401, 403)) throw failure
                mutable.update { it.copy(invitationError = true) }
            }
        } else mutable.update { it.copy(invitation = null, invitationError = false) }
    }
    fun selectQuestion(id: String) {
        if (state.value.busy || state.value.startPending) return
        state.value.home?.decks?.forEachIndexed { deck, value ->
            val question = value.questions.indexOfFirst { it.id == id }
            if (question >= 0) mutable.update { it.copy(deck = deck, question = question) }
        }
    }
    fun selectDeck(index: Int) {
        if (state.value.startPending || state.value.busy) return
        mutable.update { it.copy(deck = index, question = 0) }
    }
    fun moveQuestion(delta: Int) {
        if (state.value.startPending || state.value.busy) return
        val count = state.value.selectedDeck?.questions?.size ?: return
        if (count > 0) mutable.update { it.copy(question = (it.question + delta + count) % count) }
    }
    fun shuffle() {
        val count = state.value.selectedDeck?.questions?.size ?: return
        if (count > 1) moveQuestion(kotlin.random.Random.nextInt(1, count))
    }
    fun preference(enable: Boolean) = runWork {
        val home = state.value.home ?: return@runWork
        val couple = home.couple ?: return@runWork
        val access = source.setIntimacy(couple, enable).required()
        sessions.ensureCurrent(stamp)
        if (!enable) {
            home.active?.takeIf { it.deck == INTIMACY }?.let { save(draftKey(it.id), "") }
            mutable.update { it.copy(home = home.copy(intimacy = access,
                active = home.active?.takeUnless { s -> s.deck == INTIMACY },
                recent = home.recent.filterNot { s -> s.deck == INTIMACY },
                decks = home.decks.filterNot { d -> d.id == INTIMACY }), daily = null) }
        }
        source.changed()
        val updated = source.duetHome().required()
        sessions.ensureCurrent(stamp)
        mutable.update { it.copy(home = updated, fresh = true) }
    }
    fun startSpark() = begin(null)
    fun replaceActive(id: String) = begin(id)
    private fun begin(replaceId: String?) = runWork {
        val current = state.value
        current.home?.active?.takeIf { it.open && replaceId == null && !current.startPending }?.let {
            accept(source.get(it.id).required()); return@runWork
        }
        val couple = current.home?.couple ?: return@runWork
        val question = current.selectedQuestion ?: return@runWork
        val intent = read<SparkStartIntent>(intentKey)?.takeIf { it.couple == couple }
            ?: SparkStartIntent(Uuid.random().toString(), couple, question.id, replaceId)
        save(intentKey, json.encodeToString(intent))
        mutable.update { it.copy(startPending = true) }
        val result = source.start(intent)
        if (result is NetworkAPIResult.Error && result.failure.status in listOf(400, 403, 404, 409)) {
            save(intentKey, ""); mutable.update { it.copy(startPending = false) }
        }
        val session = result.required(); sessions.ensureCurrent(stamp)
        save(intentKey, ""); mutable.update { it.copy(startPending = false) }
        intent.replaceId?.let { save(draftKey(it), ""); save(guessKey(it), "") }
        accept(session); source.changed()
    }
    fun openSession(id: String) = runWork { accept(source.get(id).required()) }
    fun browse() {
        if (state.value.session?.open == true || state.value.busy) return
        room?.let { matrix.closeRoom(it, owner) }; room = null; roomObserver?.cancel(); decrypt?.cancel()
        mutable.update { it.copy(session = null, answers = emptyMap(), draft = SparkDraft(), secure = false,
            secureConnecting = false, secureMessage = null) }
        // The home snapshot predates the just-completed Spark. Refresh history
        // now so All decks immediately includes the question the couple finished.
        refresh()
    }
    fun draft(text: String) = changeDraft { it.copy(text = text.take(SPARK_ANSWER_LIMIT)) }
    fun pick(index: Int) = changeDraft { it.copy(pick = index) }
    fun guess(index: Int?) = changeDraft { it.copy(guess = index) }
    private fun changeDraft(change: (SparkDraft) -> SparkDraft) {
        val current = state.value
        if (!current.canEdit) return
        val id = current.session?.id ?: return
        val draft = change(current.draft)
        mutable.update { it.copy(draft = draft, error = null) }
        try { save(draftKey(id), json.encodeToString(draft)) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { mutable.update { it.copy(error = "Your draft could not be saved on this device. Keep this screen open and try again.") } }
    }
    fun submit() = runWork {
        val session = state.value.session ?: return@runWork
        val draft = state.value.draft
        if (!session.open || session.submitted(stamp.accountId)) return@runWork
        val reply = state.value.reply()
        if (reply == null && draft.envelope == null) return@runWork
        // Persist the exact ciphertext BEFORE the request. A timeout/restart reuses it.
        val envelope = draft.envelope ?: matrix.encryptSparkAnswer(session, requireNotNull(reply)).getOrElse {
            throw SparkRequestFailure(null, "Your answer is kept. Secure chat is not ready to encrypt it yet; retry in a moment.")
        }
        val pending = draft.copy(envelope = envelope)
        save(guessKey(session.id), draft.guess?.toString().orEmpty())
        save(draftKey(session.id), json.encodeToString(pending))
        mutable.update { it.copy(draft = pending) }
        val result = source.answer(session.id, envelope)
        if (result is NetworkAPIResult.Error && result.failure.status == 400) {
            // A validation rejection is definitive; the user may correct the retained draft.
            val editable = pending.copy(envelope = null)
            save(draftKey(session.id), json.encodeToString(editable))
            mutable.update { it.copy(draft = editable) }
        }
        accept(result.required()); source.changed()
    }
    fun skipDaily(id: String) = runWork {
        val current = state.value
        if ((current.home?.active ?: current.daily?.session)?.id != id) return@runWork
        val skipped = source.skip(id).required()
        sessions.ensureCurrent(stamp)
        save(draftKey(id), "")
        save(guessKey(id), "")
        mutable.update { it.copy(home = it.home?.copy(active = null), daily = it.daily?.copy(session = skipped)) }
        source.changed()
    }
    fun skip() = runWork {
        val session = state.value.session ?: return@runWork
        accept(source.skip(session.id).required()); source.changed()
    }
    fun publishCard() = runWork {
        val session = state.value.session ?: return@runWork
        if (session.state == "skipped" || session.deck == INTIMACY || session.creator != stamp.accountId || session.cardEventId.isNotEmpty()) return@runWork
        val event = matrix.publishSparkCard(session).getOrElse {
            throw SparkRequestFailure(null, "Your Duet is saved. Its chat card could not be sent; tap Add to chat to retry.")
        }
        accept(source.card(session.id, event).required())
    }
    fun retryKeys() {
        val session = state.value.session ?: return
        mutable.update { it.copy(keyError = false, secure = false, secureConnecting = true, secureMessage = null) }
        matrix.retryRoom(session.roomId, owner)
    }
    fun openRecovery() {
        mutable.update { it.copy(recovery = it.recovery.copy(open = true, error = null)) }
        recoveryTask {
            val session = state.value.session ?: throw IllegalStateException()
            val status = matrix.sparkRecoveryStatus(session).getOrThrow()
            updateRecovery { it.copy(status = status) }
        }
    }
    fun closeRecovery() {
        recoveryWork?.cancel()
        mutable.update { it.copy(recovery = it.recovery.copy(open = false, key = "", confirmation = "", busy = false, creating = false)) }
    }
    fun generateRecoveryKey() { updateRecovery { it.copy(key = newSparkRecoveryKey(), confirmation = "", creating = true, error = null) } }
    fun recoveryKey(value: String) { updateRecovery { it.copy(key = value.take(100), error = null) } }
    fun recoveryConfirmation(value: String) { updateRecovery { it.copy(confirmation = value.take(100), error = null) } }
    fun recoverExisting() { updateRecovery { it.copy(creating = false, key = "", confirmation = "", status = SparkRecoveryStatus.Locked, error = null) } }
    fun enableRecovery() = recoveryTask {
        val session = state.value.session ?: error("No conversation")
        val ui = state.value.recovery
        require(ui.key.filterNot(Char::isWhitespace) == ui.confirmation.filterNot(Char::isWhitespace))
        matrix.enableSparkRecovery(session, ui.key).getOrThrow()
        updateRecovery { it.copy(status = SparkRecoveryStatus.Ready, key = "", confirmation = "", creating = false) }
        backupHistory()
    }
    fun unlockRecovery() = recoveryTask {
        val session = state.value.session ?: error("No conversation")
        matrix.unlockSparkRecovery(session, state.value.recovery.key).getOrThrow()
        updateRecovery { it.copy(status = SparkRecoveryStatus.Ready, key = "", confirmation = "", creating = false,
            message = "Recovery is unlocked on this phone. Open an older Duet to read its saved answers.") }
        decrypt?.cancel(); decrypt = null
        mutable.update { it.copy(keyError = false) }; decryptAnswers()
    }
    fun backupRecovery() = recoveryTask {
        if (state.value.recovery.status == SparkRecoveryStatus.Pending) {
            matrix.resumeSparkRecovery(requireNotNull(state.value.session)).getOrThrow()
            updateRecovery { it.copy(status = SparkRecoveryStatus.Ready) }
        }
        backupHistory()
    }
    private suspend fun backupHistory() {
        var cursor: String? = null
        var backedUp = 0
        var unavailable = 0
        val visited = mutableSetOf<String>()
        do {
            val page = source.history(cursor).required()
            sessions.ensureCurrent(stamp)
            for (id in page.ids) {
                if (!visited.add(id)) continue
                val session = source.get(id).required()
                sessions.ensureCurrent(stamp)
                if (session.answers.isNotEmpty()) {
                    val result = matrix.backUpSparkAnswers(session)
                    if (result.isSuccess) backedUp += result.getOrThrow() else unavailable += session.answers.size
                    updateRecovery { it.copy(message = "Saved $backedUp answers…") }
                }
            }
            require(page.next == null || page.next != cursor)
            cursor = page.next
        } while (cursor != null)
        updateRecovery { it.copy(message = if (unavailable == 0)
            "$backedUp answers saved in your encrypted backup. New answers are backed up when they sync on this phone."
            else "$backedUp answers saved. $unavailable answers could not be backed up. Keep your old phone and retry when connected; missing keys may require another existing device.") }
    }
    private fun updateRecovery(block: (SparkRecoveryUi) -> SparkRecoveryUi) {
        sessions.ensureCurrent(stamp); mutable.update { it.copy(recovery = block(it.recovery)) }
    }
    private fun recoveryTask(block: suspend () -> Unit) {
        if (recoveryWork?.isActive == true) return
        recoveryWork = viewModelScope.launch {
            updateRecovery { it.copy(busy = true, error = null) }
            try { block() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { updateRecovery { it.copy(error = "Recovery could not finish. Check your connection and the recovery key for this account, then retry. Existing backups have not been replaced.") } }
            finally { if (sessions.stamp() == stamp) updateRecovery { it.copy(busy = false) } }
        }
    }

    private suspend fun accept(session: SparkSession) {
        sessions.ensureCurrent(stamp)
        val old = state.value.session
        read<SparkStartIntent>(intentKey)?.takeIf { it.id == session.id && it.couple == session.couple }?.let {
            save(intentKey, ""); mutable.update { it.copy(startPending = false) }
        }
        require(session.couple == state.value.home?.couple)
        val draft = if (old?.id == session.id) state.value.draft else read<SparkDraft>(draftKey(session.id)) ?: SparkDraft()
        val finished = !session.open || session.submitted(stamp.accountId)
        if (finished) save(draftKey(session.id), "")
        if (session.state == "skipped") save(guessKey(session.id), "")
        val guess = sessions.getSession(guessKey(session.id))?.toIntOrNull()
        mutable.update { it.copy(session = session, privateGuess = guess, fresh = true, draft = if (finished) SparkDraft() else draft,
            answers = if (old?.id == session.id && session.state != "skipped") it.answers else emptyMap()) }
        if (session.state == "skipped") { decrypt?.cancel(); return }
        if (room != session.roomId) {
            room?.let { matrix.closeRoom(it, owner) }; roomObserver?.cancel()
            room = session.roomId
            mutable.update { it.copy(secure = false, secureConnecting = true, secureMessage = null) }
            roomObserver = viewModelScope.launch {
                matrix.observeRoom(session.roomId).map { it.availability to it.sparkBackupPending }.distinctUntilChanged().collect { (availability, backupPending) ->
                    mutable.update { it.copy(backupPending = backupPending) }
                    if (availability is MatrixChatAvailability.Unavailable) {
                        decrypt?.cancel(); recoveryWork?.cancel()
                        mutable.update { it.copy(answers = emptyMap(), draft = SparkDraft(), session = null,
                            home = null, daily = null, invitation = null, secure = false, secureConnecting = false, secureMessage = null,
                            fresh = false, recovery = SparkRecoveryUi(), error = availability.message) }
                        return@collect
                    }
                    val ready = availability is MatrixChatAvailability.Ready
                    mutable.update { it.copy(secure = ready, secureConnecting = availability is MatrixChatAvailability.Loading,
                        secureMessage = when (availability) {
                            is MatrixChatAvailability.Error -> availability.message
                            is MatrixChatAvailability.Offline -> availability.message
                            else -> null
                        }) }
                    if (ready) {
                        if (state.value.recovery.status == null && recoveryWork?.isActive != true) recoveryTask {
                            matrix.sparkRecoveryStatus(requireNotNull(state.value.session)).getOrNull()?.let { status -> updateRecovery { it.copy(status = status) } }
                        }
                        decryptAnswers()
                    }
                }
            }
            matrix.openRoom(session.roomId, owner)
        }
        if (state.value.secure) decryptAnswers()
    }
    private fun decryptAnswers() {
        val session = state.value.session ?: return
        if (session.state == "skipped" || session.answers.isEmpty() || !visible) return
        if (state.value.answers.keys.containsAll(session.answers.map { it.author })) return
        if (decrypt?.isActive == true) return
        decrypt = viewModelScope.launch {
            val values = linkedMapOf<Long, String>()
            for (answer in session.answers) {
                val text = matrix.decryptSparkAnswer(session, answer).getOrNull()
                sessions.ensureCurrent(stamp)
                if (text == null) {
                    mutable.update { it.copy(keyError = true) }; return@launch
                }
                values[answer.author] = text
            }
            if (state.value.session?.id == session.id && state.value.session?.revision == session.revision) {
                mutable.update { it.copy(answers = values, keyError = false) }
            }
        }
    }
    private inline fun <reified T> read(key: String): T? = sessions.getSession(key)?.takeIf { it.isNotBlank() }?.let { json.decodeFromString<T>(it) }
    private fun save(key: String, value: String) { sessions.ensureCurrent(stamp); sessions.saveSession(value, key) }
    private fun runWork(showBusy: Boolean = true, action: suspend () -> Unit) {
        if (work?.isActive == true || sessions.stamp() != stamp) return
        work = viewModelScope.launch {
            if (showBusy) mutable.update { it.copy(busy = true, error = null) }
            try { action() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) {
                sessions.ensureCurrent(stamp)
                val denied = (failure as? SparkRequestFailure)?.status in listOf(401, 403, 404)
                if (denied || state.value.home?.intimacy?.available == true) clearPrivatePreview()
                if (denied) {
                    decrypt?.cancel()
                    state.value.session?.let { initialId = it.id }
                }
                mutable.update { it.copy(error = (failure as? SparkRequestFailure)?.message ?: "Duets could not be updated. Your draft is kept; please retry.", fresh = false,
                    session = if (denied) null else it.session, answers = if (denied) emptyMap() else it.answers,
                    draft = if (denied) SparkDraft() else it.draft, home = if (denied) null else it.home,
                    daily = if (denied) null else it.daily, invitation = if (denied) null else it.invitation) }
            } finally { mutable.update { it.copy(loading = false, busy = false) } }
        }
    }
    override fun onCleared() { room?.let { matrix.closeRoom(it, owner) } }
}
