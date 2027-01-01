package com.srisu.srisu.features.sparks.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.srisu.srisu.components.NavigationBackButton
import com.srisu.srisu.components.rememberDraftEditor
import com.srisu.srisu.core.identity.partnerDisplayName
import com.srisu.srisu.features.chat.matrix.ChatPartnerIdentity
import com.srisu.srisu.features.chat.matrix.presentation.PartnerAvatar
import com.srisu.srisu.features.sparks.data.*
import com.srisu.srisu.theme.HomeSpace as Q
import com.srisu.srisu.theme.QuestionsStyle as QS

/** Catalogue-only search. Never indexes private answer text or encrypted payloads. */
internal fun questionMatches(decks: List<SparkDeck>, query: String): List<SparkQuestion> {
    val terms = query.trim().split(Regex("\\s+")).filter(String::isNotBlank)
    return decks.filterNot { it.id == INTIMACY }.flatMap { deck -> deck.questions.filter { question -> terms.all { term ->
        question.text.contains(term, ignoreCase = true) || deck.name.contains(term, ignoreCase = true)
    } } }
}

@Composable internal fun SparkContent(
    state: SparkState, onBack: () -> Unit, onChat: () -> Unit, onRefresh: () -> Unit,
    onStart: () -> Unit, onDraft: (String) -> Unit, onSubmit: () -> Unit, onSkip: () -> Unit,
    onOpen: (String) -> Unit, onBrowse: () -> Unit, onCard: () -> Unit, onKeys: () -> Unit,
    onRecovery: () -> Unit = {}, page: QuestionPage = QuestionPage.HOME, selection: String? = null,
    onNavigate: (QuestionPage, String?) -> Unit = { _, _ -> }, onConnect: () -> Unit = {},
    onInvitations: () -> Unit = {}, tab: Boolean = false,
    select: (String) -> Unit = {}, move: (Int) -> Unit = {}, pick: (Int) -> Unit = {},
    guess: (Int?) -> Unit = {}, preference: (Boolean) -> Unit = {}, replace: (String) -> Unit = {},
    follow: (SparkSession) -> Unit = {},
) {
    MaterialTheme(colorScheme = Q.colors, typography = QS.type(MaterialTheme.typography)) {
        val session = state.session
        val home = state.home
        val root = page == QuestionPage.HOME && session == null
        val deck = home?.decks?.find { d -> d.id == selection || d.questions.any { it.id == selection } }
        val preview = page == QuestionPage.TOPIC || page == QuestionPage.PREVIEW
        val target = deck?.questions?.find { it.id == selection } ?: deck?.questions?.firstOrNull()
        var initialized by remember(selection) { mutableStateOf(false) }
        LaunchedEffect(target, state.busy, state.startPending) {
            if (preview && target != null && !initialized && !state.busy && !state.startPending) {
                select(target.id)
                initialized = true
            }
        }
        val prompt = if (initialized) state.selectedQuestion?.takeIf { it.deck == deck?.id } ?: target else target
        val active = home?.active?.takeIf { it.open }
        var skipId by remember { mutableStateOf<String?>(null) }
        var confirmingOff by remember { mutableStateOf(false) }
        var query by remember { mutableStateOf("") }
        val focus = LocalFocusManager.current
        val writing = session?.open == true && !session.submitted(state.account)
        val title = when {
            writing -> "Your reply"
            session?.open == true -> "Your sealed reply"
            session != null || page == QuestionPage.HISTORY -> "Our letters"
            page == QuestionPage.INTIMACY -> "Intimacy"
            page == QuestionPage.SEARCH -> "Find a prompt"
            else -> deck?.name ?: "Duets"
        }
        val gated = page == QuestionPage.INTIMACY || (preview && deck?.id == INTIMACY && home.intimacy?.available != true)
        BoxWithConstraints(Modifier.fillMaxSize().imePadding()) {
            val compactFooter = maxHeight < 640.dp || LocalDensity.current.fontScale > 1.25f
            val skipButton: @Composable () -> Unit = {
                if (session?.open == true) TextButton({ skipId = session.id }, enabled = !state.busy) { Text("Skip this Duet", color = Q.muted) }
            }
            Scaffold(modifier = Modifier.fillMaxSize(), containerColor = Q.paper, contentWindowInsets = WindowInsets(0,0,0,0),
                topBar = {
                    if (!root) Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 6.dp).heightIn(min = 58.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        NavigationBackButton(onBack)
                        Text(title, Modifier.weight(1f).semantics { heading() }, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
                        when {
                            session != null -> IconButton(onRecovery, enabled = state.secure) { Icon(Icons.Outlined.Key, "Protect and recover answers") }
                            deck?.id == INTIMACY && !gated -> IconButton({ onNavigate(QuestionPage.INTIMACY, null) }) { Icon(Icons.Outlined.Lock, "Intimacy settings") }
                            else -> IconButton(onRefresh, enabled = !state.busy) { Icon(Icons.Outlined.Refresh, "Refresh") }
                        }
                    }
                },
                bottomBar = {
                    if (writing) {
                        Column(Modifier.navigationBarsPadding().padding(horizontal = 19.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (!compactFooter) SealNotice(state)
                            val retry = state.draft.envelope != null
                            val canSend = state.fresh && state.secure && !state.busy && (retry || state.reply() != null)
                            MainAction(when {
                                retry -> "Retry answer"
                                session.submittedBy.isEmpty() -> "Seal my reply"
                                else -> "Seal & reveal"
                            }, { focus.clearFocus(); onSubmit() }, canSend, Icons.Outlined.Lock)
                            if (!compactFooter) skipButton()
                        }
                    }
                }) { insets ->
                BoxWithConstraints(Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets), contentAlignment = Alignment.TopCenter) {
                    val compact = maxWidth < 360.dp
                    val gutter = if (compact) 15.dp else 20.dp
                    key(session?.id, session?.state, session?.submitted(state.account), page, selection) {
                        Column(Modifier.widthIn(max = 520.dp).fillMaxSize().verticalScroll(rememberScrollState())
                            .testTag("questions-scroll").then(if (writing || tab) Modifier else Modifier.navigationBarsPadding()),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            if (root) Lake(tab, onBack, onNavigate)
                            Column(Modifier.fillMaxWidth().padding(horizontal = gutter).padding(top = if (root) 0.dp else 10.dp, bottom = 18.dp),
                                verticalArrangement = Arrangement.spacedBy(if (root) 9.dp else 15.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                if (state.busy && home == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                                state.error?.let { Note("Couldn’t update Duets", it, Icons.Outlined.CloudOff, "Retry", onRefresh) }
                                when {
                                    state.loading && home == null -> Text("Loading Duets…")
                                    home == null -> if (state.error == null) Note("Duets are unavailable", "Reconnect to try again.", Icons.Outlined.CloudOff, "Retry", onRefresh)
                                    session != null -> {
                                        ReplyPane(state, onDraft, pick, guess, compactFooter, onKeys, onRecovery, onChat, follow)
                                        if (!writing || compactFooter) skipButton()
                                        if (session.creator == state.account && session.cardEventId.isBlank() && session.deck != INTIMACY && session.state != "skipped")
                                            TextButton(onCard, enabled = state.secure && !state.busy) { Text("Add to chat") }
                                        if (!writing) TextButton(onBrowse) { Text("Back to Duets") }
                                    }
                                    page == QuestionPage.SEARCH -> {
                                        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().testTag("question-search"),
                                            placeholder = { Text("Try “song” or “playful”") }, singleLine = true,
                                            leadingIcon = { Icon(Icons.Outlined.Search, null) }, trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Outlined.Close, "Clear search") } },
                                            shape = Q.pill, colors = fieldColors(), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }))
                                        Text(if (query.isBlank()) "Searches prompts and moods only" else "Search results", style = MaterialTheme.typography.bodyMedium)
                                        val results = questionMatches(home.decks, query)
                                        if (results.isEmpty()) Note("No questions found", "Try a different word or browse a topic.", Icons.Outlined.Search, "Clear search", { query = "" })
                                        results.forEach { question -> QuestionRow(question.text, question.deck, { onNavigate(QuestionPage.PREVIEW, question.id) }) }
                                    }
                                    root && home.couple == null -> {
                                        NoPartner(state, onConnect, onInvitations, onRefresh)
                                        TextButton({ onNavigate(QuestionPage.SEARCH, null) }) { Text("Browse sample prompts") }
                                    }
                                    page == QuestionPage.HISTORY -> {
                                        Text("Recently opened together", color = Q.muted)
                                        val answered = home.recent.filter { it.revealed }
                                        if (answered.isEmpty()) Note("Your first letter goes here", "After you both reply, revisit it together.", Icons.Outlined.MailOutline, "Back to Duets", onBrowse)
                                        answered.forEach { QuestionRow(home.promptText(it), it.deck, { onOpen(it.id) }) }
                                    }
                                    gated -> IntimacyPane(state, preference, { confirmingOff = true }, onBrowse, onNavigate)
                                    preview && prompt != null && deck != null -> {
                                        PreviewPane(state, deck, prompt, move)
                                        when {
                                            home.couple == null -> MainAction("Find your partner", onConnect)
                                            home.unavailable != null -> Note("Getting ready", home.unavailable, Icons.Outlined.Lock, "Open chat", onChat)
                                            state.startPending -> MainAction("Retry starting Duet", onStart, !state.busy)
                                            active != null -> {
                                                if (prompt.id != active.questionId) Note("One Duet at a time", "Finish or skip your open Duet before starting this one.", Icons.Outlined.Lock)
                                                MainAction("Return to open Duet", { onOpen(active.id) })
                                                if (prompt.id != active.questionId) TextButton({ skipId = active.id }, enabled = !state.busy && initialized) { Text("Skip current & choose this") }
                                            }
                                            else -> MainAction("Start this Duet", onStart, initialized && state.fresh && state.selectedQuestion?.id == prompt.id && !state.busy)
                                        }
                                    }
                                    preview -> Note("Prompt unavailable", "Return to Duets to choose another mood.", Icons.Outlined.Lock, "Back to Duets", onBrowse)
                                    else -> {
                                        state.dailyError?.let { Note("Couldn’t refresh", it, Icons.Outlined.CloudOff, "Retry", onRefresh) }
                                        home.unavailable?.let { Note("Getting ready", it, Icons.Outlined.Lock, "Open chat", onChat) }
                                        val current = active ?: state.daily?.session
                                        if (current != null) CurrentDuet(state, current, onOpen) { skipId = current.id }
                                        if (state.startPending) MainAction("Retry starting Duet", onStart, !state.busy)
                                        Moods(home, compact, onNavigate)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (skipId != null || confirmingOff) {
            val replacing = session == null && preview
            val close = { skipId = null; confirmingOff = false }
            AlertDialog(onDismissRequest = close, title = { Text(if (confirmingOff) "Turn off Intimacy?" else "Skip for both of you?") },
                text = { Text(if (confirmingOff) "Both of you will lose access to past intimate letters until you both opt in again. Unfinished replies will be discarded. Existing chat messages and backups stay in place."
                    else "Any sealed reply to this prompt will be discarded without opening it. This can’t be undone.") },
                confirmButton = { TextButton({
                    when {
                        confirmingOff -> preference(false)
                        replacing -> skipId?.let(replace)
                        session != null && session.id == skipId -> onSkip()
                        session == null && (active ?: state.daily?.session)?.id == skipId -> onSkip()
                    }
                    close()
                }, enabled = !state.busy) { Text(if (confirmingOff) "Turn off" else if (replacing) "Skip & start" else "Skip for both") } },
                dismissButton = { TextButton(close) { Text("Cancel") } })
        }
    }
}

@Composable internal fun MainAction(label: String, action: () -> Unit, enabled: Boolean = true, icon: ImageVector? = null) {
    Button(action, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("question-primary"), enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = Q.ink, contentColor = Q.paper), shape = Q.pill) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(18.dp))
            Spacer(Modifier.width(7.dp))
        }
        Text(label, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }
}

@Composable internal fun AnswerEditor(state: SparkState, onDraft: (String) -> Unit) {
    key(state.session?.id) {
        val editor = rememberDraftEditor(state.draft.text)
        val bringIntoView = remember { BringIntoViewRequester() }
        var focused by remember { mutableStateOf(false) }
        val keyboard = WindowInsets.ime.getBottom(LocalDensity.current)
        LaunchedEffect(focused, keyboard) {
            if (focused && keyboard > 0) {
                // Recalculate after the native keyboard has resized the viewport.
                withFrameNanos { }
                bringIntoView.bringIntoView()
            }
        }
        Column(Modifier.fillMaxWidth().background(Q.warm, QS.row).padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(if (state.picks.isEmpty()) "Your note" else "Why? · Optional", Modifier.padding(horizontal = 15.dp), style = MaterialTheme.typography.labelLarge)
            OutlinedTextField(editor.value, { value -> if (value.text.length <= SPARK_ANSWER_LIMIT && editor.edit(value)) onDraft(value.text) },
                Modifier.fillMaxWidth().bringIntoViewRequester(bringIntoView).onFocusChanged { focused = it.isFocused }.testTag("question-answer"), enabled = state.canEdit, minLines = if (state.picks.isEmpty()) 4 else 2, maxLines = 8,
                placeholder = { Text(if (state.picks.isEmpty()) "A few words are enough…" else "A little detail…") }, textStyle = MaterialTheme.typography.bodyLarge,
                shape = QS.row, colors = fieldColors())
            Row(Modifier.fillMaxWidth().padding(horizontal = 15.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (state.draft.envelope != null) "Submission pending · draft kept" else "Private draft · saved on this device", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Q.muted)
                if (editor.value.text.length > 1800) {
                    val tooLong = state.draft.pick != null && state.reply() == null
                    Text(if (tooLong) "Shorten your note to include your pick" else "${editor.value.text.length}/$SPARK_ANSWER_LIMIT",
                        Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = if (tooLong) MaterialTheme.colorScheme.error else Q.muted)
                }
            }
        }
    }
}

@Composable private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Q.warm, unfocusedContainerColor = Q.warm, disabledContainerColor = Q.warm,
    unfocusedBorderColor = QS.invisible, focusedBorderColor = Q.ink, disabledBorderColor = QS.invisible,
    cursorColor = Q.ink, focusedTextColor = Q.ink, unfocusedTextColor = Q.ink,
)

@Composable internal fun MemberAvatar(member: SparkMember, size: Int) {
    PartnerAvatar(ChatPartnerIdentity(partnerDisplayName(member.id, member.name), member.photo, member.id), size.dp, MaterialTheme.typography.bodySmall)
}

@Composable internal fun KeyNotice(secure: Boolean, onRecovery: () -> Unit, onKeys: () -> Unit) {
    Note("Answers unavailable on this device", "Your answers are still encrypted. Reconnect and retry. On a new phone, unlock your encrypted backup with your recovery key. Answers never backed up need an existing device.", Icons.Outlined.Lock)
    TextButton(onClick = onRecovery, enabled = secure) { Text("Recover answers") }
    TextButton(onClick = onKeys) { Text("Retry secure sync") }
}

@Composable internal fun NoPartner(state: SparkState, onConnect: () -> Unit, onInvitations: () -> Unit, onRefresh: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 36.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {

        Text(when { state.invitation?.incoming == true -> "Your invitation is here"; state.invitation != null -> "Your invitation is sent"; else -> "Who’s your other half?" }, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Text(when { state.invitation?.incoming == true -> "${state.invitation.name} wants to share this space with you."
            state.invitation != null -> "Once ${state.invitation.name} joins, your questions and answers will live here."
            else -> "Connect with your person. A little question can become your favourite conversation." },
            style = MaterialTheme.typography.bodyLarge, color = Q.muted, textAlign = TextAlign.Center)
        if (state.invitationError) Note("Couldn’t check invitations", "Your connection status needs a refresh.", Icons.Outlined.CloudOff, "Retry", onRefresh)
        Button(onClick = if (state.invitation != null || state.invitationError) onInvitations else onConnect, shape = Q.pill, enabled = !state.loading && !state.busy, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(if (state.invitation != null || state.invitationError) "View invitations" else "Connect with your partner")
        }
        if (state.invitation == null && !state.invitationError) TextButton(onClick = onInvitations) { Text("Check invitations") }
    }
}

@Composable internal fun Note(title: String, text: String, icon: ImageVector, action: String? = null, onAction: () -> Unit = {}) {
    Surface(color = Q.warm, shape = QS.row) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(icon, null, Modifier.size(18.dp), tint = Q.muted)
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            Text(text, style = MaterialTheme.typography.bodyMedium, color = Q.muted)
            if (action != null) TextButton(onClick = onAction) { Text(action) }
        }
    }
}


@Composable private fun QuestionRow(text: String, deck: String, action: () -> Unit) {
    Surface(onClick = action, color = Q.paper, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MoodArt(deck, 52)
            Column(Modifier.weight(1f)) {
                Text(text, style = MaterialTheme.typography.bodyLarge)
                Text(deck.replaceFirstChar { it.uppercase() }, color = Q.muted, style = MaterialTheme.typography.bodyMedium)
            }
            Icon(Icons.Outlined.ChevronRight, null)
        }
    }
    HorizontalDivider(color = Q.line)
}
