package com.srisu.srisu.features.challenges.presentation

import com.srisu.srisu.core.identity.partnerDisplayName

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.srisu.srisu.features.challenges.data.*
import com.srisu.srisu.theme.*
import org.jetbrains.compose.resources.painterResource
import srisu.composeapp.generated.resources.*

import androidx.compose.foundation.lazy.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.semantics.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.srisu.srisu.components.*
import com.srisu.srisu.features.chat.matrix.ChatPartnerIdentity
import com.srisu.srisu.features.chat.matrix.presentation.PartnerAvatar
import com.srisu.srisu.features.couplechat.presentation.ProtectConversation
import com.srisu.srisu.features.moments.presentation.MomentLifecycle
import com.srisu.srisu.features.moments.presentation.MomentError
import org.koin.compose.viewmodel.koinViewModel

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable fun ChallengeScreen(id: String?, onBack: () -> Unit, onChat: (String?) -> Unit,
    onMoment: (Long) -> Unit, vm: ChallengeViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(id) { vm.open(id) }
    MomentLifecycle(vm::visible)
    ProtectConversation()
    var detailFromList by rememberSaveable { mutableStateOf(false) }
    val back: () -> Unit = {
        if (detailFromList && !state.busy && state.pending == null) {
            vm.browse(state.historyTab); detailFromList = false
        } else onBack()
    }
    BackHandler(enabled = detailFromList, onBack = back)
    val current = state.session
    val songs = key(current?.id, current?.roomId, current?.cardEventId, current?.state) {
        remember { vm.songs(current) }.collectAsStateWithLifecycle(ChallengeSongs()).value
    }
    ChallengeContent(state, back, { onChat(null) }, onMoment, vm::retry,
        { if (!state.busy && state.pending == null) { detailFromList = true; vm.select(it) } }, vm::collection,
        vm::filter, { if (!state.busy) { vm.browse(it); detailFromList = false } },
        { if (!state.busy) { detailFromList = true; vm.openSession(it) } }, vm::invite, vm::action, vm::moreHistory, vm::publishCard, songs, vm::contribute, onChat)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable internal fun ChallengeContent(state: ChallengeState, onBack: () -> Unit, onChat: () -> Unit,
    onMoment: (Long) -> Unit, onRetry: () -> Unit, onSelect: (ChallengeActivity) -> Unit,
    onCollection: (String) -> Unit, onFilter: (Boolean, Boolean) -> Unit, onBrowse: (Boolean) -> Unit,
    onOpen: (String) -> Unit, onInvite: () -> Unit, onAction: (String) -> Unit,
    onMore: () -> Unit, onCard: () -> Unit, songs: ChallengeSongs = ChallengeSongs(), share: Contribution? = null,
    songChat: (String?) -> Unit = { onChat() }) {
    val colors = MaterialTheme.colorScheme
    val home = state.home
    val session = state.session
    val activity = session?.activity ?: state.selected
    var all by rememberSaveable(home?.couple) { mutableStateOf(false) }
    var drawn by rememberSaveable(home?.couple) { mutableStateOf(false) }
    var free by rememberSaveable { mutableStateOf(false) }
    var options by remember(session?.id) { mutableStateOf(false) }
    var confirmEnd by remember(session?.id, session?.state) { mutableStateOf(false) }
    val history = activity == null && state.historyTab
    val catalogue = activity == null && !history && all
    val discovery = activity == null && !history && !catalogue
    val catalogueScroll = rememberLazyListState()
    val historyScroll = rememberLazyListState()
    val detailScroll = rememberLazyListState()
    val drawScroll = rememberLazyListState()
    val scroll = when {
        history -> historyScroll
        catalogue -> catalogueScroll
        discovery -> drawScroll
        else -> detailScroll
    }
    val canNavigate = !state.busy && state.pending == null
    val back: () -> Unit = {
        when {
            history && canNavigate -> onBrowse(false)
            catalogue -> all = false
            else -> onBack()
        }
    }
    BackHandler(enabled = history || catalogue, onBack = back)
    val browse: (Boolean) -> Unit = { showHistory ->
        if (canNavigate) {
            if (!showHistory) all = false
            drawn = false
            onBrowse(showHistory)
        }
    }
    val wash = when {
        history -> ChallengeWash.Sky
        discovery -> ChallengeWash.Mint
        session == null -> ChallengeWash.Paper
        else -> ChallengeWash.Rose
    }
    LaunchedEffect(activity?.id, session?.id, session?.state, state.error) {
        if (activity != null || state.error != null) scroll.scrollToItem(0)
    }
    val title = when {
        history -> "History"
        catalogue -> "All ideas"
        state.selected != null -> if (drawn) "Your draw" else "Challenge idea"
        else -> "Challenges"
    }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
        0f to wash.tint(colors), .66f to colors.background, 1f to colors.background))) {
        Scaffold(containerColor = colors.background.copy(alpha = 0f), topBar = {
            CenterAlignedTopAppBar(
                title = { Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                navigationIcon = { NavigationBackButton(back) },
                actions = {
                    if (!history && home?.couple != null) IconButton({ browse(true) }, enabled = canNavigate) {
                        Icon(Icons.Outlined.History, "Our trail")
                    }
                    IconButton({ options = true }) { Icon(Icons.Outlined.MoreHoriz, "Challenge options") }
                    DropdownMenu(options, { options = false }) {
                        DropdownMenuItem({ Text("Refresh") }, { options = false; onRetry() }, enabled = canNavigate)
                        if (activity != null && home?.couple != null) DropdownMenuItem({ Text("Browse ideas") },
                            { options = false; browse(false) }, enabled = canNavigate)
                        if (session?.allows("pause", state.account) == true) DropdownMenuItem({ Text("Pause for now") },
                            { options = false; onAction("pause") }, enabled = state.canAct)
                        if (session?.allows("cancel", state.account) == true) DropdownMenuItem(
                            { Text(if (session.state == "invited") "Withdraw invitation" else "End this challenge", color = colors.error) },
                            { options = false; confirmEnd = true }, enabled = state.canAct)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = colors.background.copy(alpha = 0f)))
        }) { padding ->
            Box(Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                val inset = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
                LazyColumn(Modifier.widthIn(max = 500.dp).fillMaxSize(), state = scroll,
                    contentPadding = PaddingValues(top = 8.dp, bottom = 30.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (state.loading || state.busy) item("loading") {
                        LinearProgressIndicator(inset.semantics { contentDescription = "Updating Challenge" })
                    }
                    state.error?.let { message -> item("error") { Box(inset) { MomentError(message, onRetry) } } }
                    if (state.pending != null) item("pending") {
                        Column(inset, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Checking your last action", style = MaterialTheme.typography.titleMedium)
                            Text("It may already be saved. Check before trying again.")
                            ActionPill("Check and retry", onRetry, enabled = !state.busy)
                        }
                    }
                    if (home?.couple == null) {
                        if (!state.loading && state.error == null) item("unpaired") {
                            Column(inset) {
                                Image(painterResource(Res.drawable.challenge_invite), null, Modifier.fillMaxWidth().aspectRatio(330f/131))
                                Heading("Challenges", "Something for the two of you",
                                    "Connect with your partner from Home to choose an activity together.")
                            }
                        }
                    } else if (session != null) {
                        item("progress") { InSync(state, session, songs, onAction, onChat, onMoment, browse, share, songChat) }
                        if (session.state == "invited" && session.creator == state.account) {
                            item("card") {
                                Column(inset, horizontalAlignment = Alignment.CenterHorizontally) {
                                    if (session.cardEventId.isBlank()) {
                                        Text(state.cardError ?: if (state.cardBusy) "Sending your invitation to chat…"
                                            else "Your partner can also find this invitation on Home.",
                                            style = MaterialTheme.typography.bodyMedium)
                                        if (!state.cardBusy) TextButton(onCard, enabled = state.canAct) { Text("Send invitation to chat") }
                                    }
                                    TextButton({ confirmEnd = true }, enabled = state.canAct) { Text("Withdraw invitation") }
                                }
                            }
                        }
                    } else if (activity != null) {
                        item("idea") {
                            val enter = if (drawn) inset.drawReveal(activity.id, 250) else inset
                            val ticket = if (drawn) Modifier.drawReveal(activity.id, 350) else Modifier
                            Column(enter, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Surface(modifier = ticket, shape = MaterialTheme.shapes.large, color = colors.background) {
                                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                        Heading(home.collections.find { it.id == activity.collection }?.name ?: "For you two",
                                            activity.title, activity.meta())
                                        Text(activity.description, style = MaterialTheme.typography.bodyLarge)
                                        Instructions(activity)
                                    }
                                }
                                if (home.current != null) {
                                    Text("You already have a challenge together.", style = MaterialTheme.typography.bodyMedium)
                                    ActionPill("Open your challenge", { onOpen(home.current.id) }, enabled = canNavigate)
                                } else {
                                    ActionPill("Invite ${state.partnerLabel}", onInvite, enabled = state.canAct,
                                        symbol = Icons.AutoMirrored.Outlined.ArrowForward)
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                        if (drawn && state.drawPool().size > 1) TextButton({
                                            state.drawPool().drawAnother(activity.id)?.let(onSelect)
                                        }, enabled = state.canAct) { Text("Draw again") }
                                        TextButton({ browse(false); all = true }, enabled = canNavigate) { Text("All activities") }
                                    }
                                    Text("Your partner can join or pass. SriSu saves the activity and progress. Personal notes stay in encrypted chat.",
                                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                }
                            }
                        }
                    } else if (history) {
                        item("trail") { Trail(state, onOpen) { drawn = false; onSelect(it) } }
                        if (state.history.items.isNotEmpty()) item("title") { Text("Our history", inset, style = MaterialTheme.typography.titleLarge) }
                        items(state.history.items, key = { "history:${it.id}" }) { entry ->
                            Box(inset) {
                                IdeaRow(entry.activity, challengeStatus(entry) + " · " + (entry.completedAt ?: entry.createdAt).take(10)) {
                                    if (canNavigate) onOpen(entry.id)
                                }
                            }
                        }
                        if (state.history.next != null) item("more") {
                            Box(inset) { ActionPill("Load more", onMore, enabled = canNavigate, secondary = true) }
                        }
                    } else if (catalogue) {
                        item("filters") {
                            FlowRow(inset, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(state.quick, { onFilter(state.apart, !state.quick) }, { Text("15 min or less") }, colors = sriSuFilterChipColors())
                                FilterChip(state.apart, { onFilter(!state.apart, state.quick) }, { Text("Works apart") }, colors = sriSuFilterChipColors())
                                FilterChip(free, { free = !free }, { Text("Free") }, colors = sriSuFilterChipColors())
                            }
                        }
                        val pool = state.drawPool().filter { !free || it.cost == "free" }
                        if (pool.isEmpty()) item { Text("No matches. Try clearing a filter.", inset) }
                        home.collections.forEach { group ->
                            val groupIdeas = pool.filter { it.collection == group.id }
                            if (groupIdeas.isNotEmpty()) item("group:${group.id}") {
                                Text(group.name, inset, style = MaterialTheme.typography.titleLarge)
                            }
                            items(groupIdeas, key = { it.id }) { idea ->
                                Box(inset) { IdeaRow(idea) { if (canNavigate) { drawn = false; onCollection(group.id); onSelect(idea) } } }
                            }
                        }
                    } else {
                        home.current?.let { current -> item("current") {
                            Box(inset) { ChallengeSummaryCard(current, home.members) { if (canNavigate) onOpen(current.id) } }
                        } }
                        item("draw") {
                            Box(inset) { LuckyDip(state, onFilter, { drawn = true; onSelect(it) }, {
                                free = false; onFilter(false, false); all = true
                            }) }
                        }
                    }
                }
            }
        }
    }
    if (confirmEnd && session != null && session.allows("cancel", state.account)) {
        AlertDialog(onDismissRequest = { confirmEnd = false },
            title = { Text(if (session.state == "invited") "Withdraw this invitation?" else "End this challenge?") },
            text = { Text("It will stay in your private history as ended. You can choose another activity whenever you’re ready.") },
            confirmButton = { TextButton({ confirmEnd = false; onAction("cancel") }, enabled = state.canAct) { Text("Confirm") } },
            dismissButton = { TextButton({ confirmEnd = false }) { Text("Keep it") } })
    }
}

@Composable internal fun ChallengeMark() {
    Surface(shape = MaterialTheme.shapes.pill, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Icon(Icons.Outlined.WbSunny, null, tint = MaterialTheme.colorScheme.reminder,
            modifier = Modifier.padding(MaterialTheme.spacing.small).size(MaterialTheme.spacing.chromeIcon))
    }
}
internal fun challengeStatus(session: ChallengeSession) = when (session.state) {
    "invited" -> "Invitation pending"; "active" -> if (session.confirmedBy.isEmpty()) "At your own pace" else "One of you has confirmed"
    "paused" -> "Paused · no rush"; "completed" -> "Completed together"; "declined" -> "Passed on"; else -> "Ended"
}
@Composable internal fun ChallengeSummaryCard(session: ChallengeSession, members: List<ChallengeMember>, onOpen: () -> Unit) {
    Surface(onClick = onOpen, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().padding(MaterialTheme.spacing.medium), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.compact)) {
            ChallengeMark()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.tiny)) {
                Text(session.activity.title, style = MaterialTheme.typography.titleMedium)
                Text(challengeStatus(session), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(-MaterialTheme.spacing.small)) {
                members.take(2).forEach { MemberAvatar(it) }
            }
        }
    }
}
@Composable private fun MemberAvatar(member: ChallengeMember) {
    PartnerAvatar(ChatPartnerIdentity(partnerDisplayName(member.id, member.name.ifBlank { "Your partner" }), member.photo, member.id),
        MaterialTheme.spacing.extraLarge, MaterialTheme.typography.labelMedium)
}
