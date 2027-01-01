package com.srisu.srisu.features.home.dashboard.screen

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.srisu.srisu.core.identity.displayInitial
import com.srisu.srisu.features.home.dashboard.components.*
import com.srisu.srisu.features.home.dashboard.state.*
import com.srisu.srisu.features.moments.data.Moment
import com.srisu.srisu.features.plans.data.*
import com.srisu.srisu.features.settings.ApplyOverlayAppearance
import com.srisu.srisu.theme.BetweenUs as B
import com.srisu.srisu.theme.HomeSpace as H
import com.srisu.srisu.theme.sriSuFilterChipColors
import com.srisu.srisu.theme.sriSuTypography
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.painterResource
import srisu.composeapp.generated.resources.*

@Stable
class HomeInteractions(
    val status: (String) -> Unit = {},
    val suggest: (String) -> Unit = {},
    val idea: (DateIdea, Boolean, Boolean) -> Unit = { _, _, _ -> },
    val accept: (Plan) -> Unit = {},
    val retry: () -> Unit = {},
    val reminder: (Plan, Int?) -> Unit = { _, _ -> },
    val cover: suspend (Long, Long) -> Moment? = { _, _ -> null },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeCoupleSpace(
    state: HomeUiState, load: HomeImageLoader, retry: () -> Unit,
    actions: HomeActions, interactions: HomeInteractions, modifier: Modifier, onRefresh: () -> Unit
) {
    MaterialTheme(colorScheme = H.colors, typography = H.type(sriSuTypography())) {
        var statusPicker by rememberSaveable { mutableStateOf(false) }
        var ideaPicker by rememberSaveable { mutableStateOf(false) }
        var requests by rememberSaveable { mutableStateOf(false) }
        var reminderId by rememberSaveable { mutableStateOf<Long?>(null) }
        val c = state.couple
        val canAct = !state.stale
        val canStatus = canAct && "status" !in state.blockedActions
        val canIdea = canAct && "idea" !in state.blockedActions
        val canPlan = canAct && "plan" !in state.blockedActions
        HomeLoadingMotion(state.status == HomeStatus.LOADING || c?.question is HomeSection.Loading || c?.plan is HomeSection.Loading || c?.challenge is HomeSection.Loading) {
            Surface(modifier.fillMaxSize(), color = H.paper) {
                BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    val compact = maxWidth < 360.dp
                    val inset = if (compact) 15.dp else 20.dp
                    val list = rememberLazyListState()
                    val wall = rememberWallpaper(c)
                    val scrolled by remember(list) { derivedStateOf {
                        list.firstVisibleItemIndex > 0 || list.layoutInfo.visibleItemsInfo.firstOrNull()?.let {
                            it.offset + it.size < it.size / 4
                        } == true
                    } }
                    val tinted = state.status == HomeStatus.READY && !scrolled && state.notice == null && !state.stale
                    val header by animateColorAsState(if (tinted) B.sky(wall.current.tint, B.dark) else H.paper,
                        tween(460), label = "Home sky")
                    val pin = maxHeight > 480.dp && LocalDensity.current.fontScale <= 1.3f
                    // Keep the inset painted even when a large-text heading scrolls away.
                    Spacer(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(header))
                    val heading: @Composable () -> Unit = {
                        val onSky = if (header.luminance() < .35f) H.artPaper else com.srisu.srisu.theme.LightHomeSpace.ink
                        Column(Modifier.fillMaxWidth().background(header)
                            .padding(start = inset, end = 8.dp, top = 4.dp, bottom = 4.dp)) {
                            if (state.status == HomeStatus.LOADING && c == null) HomeHeadingSkeleton()
                            else CompositionLocalProvider(LocalContentColor provides onSky) {
                                SpaceHeading(state, actions, wall.occasion, onSky)
                            }
                        }
                    }
                    val pullState = rememberPullToRefreshState()
                    val canRefresh = state.status != HomeStatus.LOADING && !state.refreshing
                    val refresh = { if (canRefresh) onRefresh() }
                    Box(
                        Modifier.widthIn(max = 560.dp).fillMaxSize().statusBarsPadding()
                            .testTag("home-pull-refresh")
                            .pullToRefresh(
                                isRefreshing = state.refreshing, state = pullState,
                                enabled = canRefresh, onRefresh = refresh
                            )
                            .semantics {
                                customActions =
                                    if (canRefresh) listOf(CustomAccessibilityAction("Refresh Home") {
                                        refresh(); true
                                    }) else emptyList()
                            }) {
                        Column {
                            if (pin) heading()
                            LazyColumn(
                                Modifier.fillMaxSize(), state = list,
                                contentPadding = PaddingValues(bottom = 20.dp)
                            ) {
                                if (!pin) item("heading") { heading() }
                                if (state.stale) homeItem("stale", inset) {
                                    RetryRow(
                                        "Showing your last update. Home couldn’t refresh.",
                                        retry
                                    )
                                }
                                if (state.notice != null) homeItem("notice", inset) {
                                    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                                        Text(
                                            state.notice,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = H.muted
                                        )
                                        if (state.pendingAction) SpaceButton(
                                            "Retry action",
                                            interactions.retry,
                                            enabled = !state.busy
                                        )
                                    }
                                }
                                when {
                                    state.status == HomeStatus.LOADING && c == null -> {
                                        homeItem("couple", inset) { HomePortraitSkeleton(compact) }
                                        homeItem("question", inset) { HomeQuestionSkeleton(compact) }
                                        homeItem("plans", inset) { HomeSectionSkeleton("plans") }
                                        homeItem("challenge", inset) { HomeSectionSkeleton("challenge") }
                                        homeItem("story", inset) { HomeSectionSkeleton("story") }
                                    }

                                    state.status == HomeStatus.FAILED -> homeItem("failed", inset) {
                                        RetryRow(
                                            "Home couldn’t load. Your connection hasn’t been checked yet.",
                                            retry
                                        )
                                    }

                                    c == null -> {
                                        item("solo") { SoloLandscape() }
                                        homeItem("unpaired", inset) { Unpaired(state, actions, retry) }
                                    }
                                    else -> {
                                        item("couple") {
                                            HomeWallpaper(wall, list, c, load, actions, canStatus,
                                                statusPicker || ideaPicker || requests || reminderId != null) { statusPicker = true }
                                            if (c.statusState == HomeStatus.FAILED) RetryRow("Statuses couldn’t refresh.", retry)
                                        }
                                        homeItem("question", inset) {
                                            key(c.id, c.account) {
                                                BetweenNotes(c, load, actions, interactions, retry, compact)
                                            }
                                        }
                                        homeItem("plans", inset) {
                                            SpaceSection(
                                                "Coming up",
                                                "All plans",
                                                { actions.onPlan(null) }) {
                                                ComingUp(
                                                    c, load,
                                                    canPlan,
                                                    actions,
                                                    interactions,
                                                    retry,
                                                    { reminderId = it },
                                                    canIdea
                                                ) { ideaPicker = true }
                                                if (c.pendingInvitations > 0) TextButton(onClick = {
                                                    requests = true
                                                }) {
                                                    Text(
                                                        "${c.pendingInvitations} ${if (c.pendingInvitations == 1) "request" else "requests"} to review",
                                                        color = H.purple
                                                    )
                                                    Icon(
                                                        Icons.AutoMirrored.Outlined.ArrowForward,
                                                        null,
                                                        Modifier.padding(start = 6.dp).size(16.dp),
                                                        tint = H.purple
                                                    )
                                                }
                                            }
                                        }
                                        homeItem("challenge", inset) { Challenge(c, actions, retry) }
                                        homeItem("story", inset) { Story(c, actions) }
                                    }
                                }
                            }
                        }
                        PullToRefreshDefaults.Indicator(
                            state = pullState, isRefreshing = state.refreshing,
                            containerColor = H.warm, color = H.ink,
                            modifier = Modifier.align(Alignment.TopCenter).semantics {
                                if (state.refreshing) {
                                    contentDescription = "Refreshing Home"
                                    liveRegion = LiveRegionMode.Polite
                                }
                            })
                    }
                }
            }
        }
        if (requests) ModalBottomSheet(
            onDismissRequest = { requests = false },
            containerColor = H.paper
        ) {
            ApplyOverlayAppearance(H.paper.luminance() < .5f)
            Column(
                Modifier.fillMaxWidth().padding(24.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("Requests for you", style = MaterialTheme.typography.titleLarge)
                if (state.status != HomeStatus.READY || state.stale) RetryRow(
                    "Requests haven’t refreshed.",
                    retry
                )
                else if (c == null) {
                    when {
                        state.invitationsLoading -> Text("Checking invitations…")
                        state.invitationsFailed -> RetryRow("Invitations couldn’t refresh.", retry)
                        state.invitation != null -> SpaceButton(
                            "Review invitation ${if (state.invitation.incoming) "from" else "to"} ${state.invitation.name}",
                            { requests = false; actions.onInvitations() },
                            modifier = Modifier.fillMaxWidth()
                        )

                        else -> Text("No invitations right now.", color = H.muted)
                    }
                } else {
                    if (c.pendingInvitations > 0) SpaceButton(
                        "${c.pendingInvitations} Plan ${if (c.pendingInvitations == 1) "request" else "requests"}",
                        { requests = false; actions.onPlanInvitations() },
                        modifier = Modifier.fillMaxWidth()
                    )
                    else if (!c.planFresh) RetryRow("Plan requests haven’t refreshed.", retry)
                    val challenge = (c.challenge as? HomeSection.Ready)?.value
                    if (challenge?.incoming == true) SpaceButton(
                        "A challenge from ${c.partner.name}",
                        { requests = false; actions.onChallenge(challenge.id) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    when (val sharing = c.sharingRequest) {
                        HomeSection.Loading -> Text("Checking sharing requests…", color = H.muted)
                        HomeSection.Failed -> RetryRow("Sharing requests couldn’t refresh.", retry)
                        is HomeSection.Ready -> if (sharing.value) SpaceButton(
                            "Review profile sharing",
                            { requests = false; actions.onSharing() },
                            modifier = Modifier.fillMaxWidth()
                        )

                        else -> Unit
                    }
                    if (c.pendingInvitations == 0 && c.planFresh && c.sharingRequest == HomeSection.Ready(
                            false
                        ) && c.challenge !is HomeSection.Loading && c.challenge !is HomeSection.Failed && challenge?.incoming != true
                    )
                        Text("No requests right now.", color = H.muted)
                }
            }
        }
        val reminderPlan = c?.featuredPlan?.takeIf { it.id == reminderId }
        if (reminderPlan != null) ModalBottomSheet(
            onDismissRequest = { reminderId = null },
            containerColor = H.paper
        ) {
            ApplyOverlayAppearance(H.paper.luminance() < .5f)
            Column(
                Modifier.fillMaxWidth().padding(24.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Remind me", style = MaterialTheme.typography.titleLarge)
                Text(reminderPlan.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    "Only on this phone. Delivery depends on notification and battery settings.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = H.muted
                )
                val selected =
                    state.reminders.choices.firstOrNull { it.plan == reminderPlan.id }?.minutes
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        null to "Off",
                        15 to "15 min before",
                        60 to "1 hour before",
                        1440 to "1 day before"
                    ).forEach { (minutes, title) ->
                        FilterChip(
                            selected == minutes,
                            { interactions.reminder(reminderPlan, minutes) },
                            enabled = c.planFresh,
                            label = { Text(title) },
                            colors = sriSuFilterChipColors()
                        )
                    }
                }
                Text(
                    state.reminders.error ?: when {
                        state.reminders.permission == "denied" -> "Notifications are disabled in this phone’s settings."
                        reminderPlan.id in state.reminders.scheduled -> "Scheduled on this phone"
                        selected != null && reminderPlan.instant.toEpochMilliseconds() - selected * 60_000L <= Clock.System.now()
                            .toEpochMilliseconds() -> "That reminder time has passed. Choose a later one."

                        selected != null -> "This phone hasn’t scheduled the reminder yet."
                        else -> "Your partner controls their own reminders."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = H.muted,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
        }
        if (statusPicker && c != null) ModalBottomSheet(
            onDismissRequest = { statusPicker = false },
            containerColor = H.paper
        ) {
            ApplyOverlayAppearance(H.paper.luminance() < .5f)
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("How are you feeling?", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Only your partner can see this. Clears after 24 hours.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = H.muted
                )
                listOf(
                    "Feeling cosy",
                    "Miss you",
                    "Busy",
                    "Happy",
                    "Thinking of you",
                    "Could use a hug",
                    "A little busy",
                    ""
                ).forEach { value ->
                    SpaceButton(
                        value.ifBlank { "Clear my status" },
                        { interactions.status(value); statusPicker = false },
                        enabled = canStatus && c.statusesFresh,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        if (ideaPicker && c != null) ModalBottomSheet(
            onDismissRequest = { ideaPicker = false },
            containerColor = H.paper
        ) {
            ApplyOverlayAppearance(H.paper.luminance() < .5f)
            Column(
                Modifier.fillMaxWidth().padding(24.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("Plans & ideas", style = MaterialTheme.typography.titleLarge)
                SpaceButton(
                    "Open your agenda",
                    { ideaPicker = false; actions.onPlan(null) },
                    icon = Icons.Outlined.CalendarToday,
                    modifier = Modifier.fillMaxWidth()
                )
                if (c.pendingInvitations > 0) SpaceButton(
                    "${c.pendingInvitations} requests to review",
                    { ideaPicker = false; requests = true },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "Shared ideas aren’t bookings. Agree a time when you’re both interested.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = H.muted
                )
                if (c.ideas is HomeSection.Loading) Text("Checking shared ideas…", color = H.muted)
                if (c.ideas is HomeSection.Failed) RetryRow("Shared ideas couldn’t refresh.", retry)
                val ideas = (c.ideas as? HomeSection.Ready)?.value?.items.orEmpty()
                ideas.forEach { idea -> IdeaPanel(idea, c, canIdea, actions, interactions) }
                if (ideas.none { it.creator == c.account }) IdeaChoices(canIdea && c.ideasFresh) {
                    interactions.suggest(
                        it
                    ); ideaPicker = false
                }
                else Text(
                    "Withdraw your current idea before sharing another.",
                    style = MaterialTheme.typography.bodySmall,
                    color = H.muted
                )
                SpaceButton(
                    "Plan a date",
                    { ideaPicker = false; actions.onPlanner() },
                    dark = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun SpaceHeading(state: HomeUiState, actions: HomeActions, occasion: Occasion, ink: Color) {
    val largeText = LocalDensity.current.fontScale > 1.3f
    val identity: @Composable (Modifier) -> Unit = { modifier ->
        Column(
            modifier.clickable(
                role = Role.Button,
                onClickLabel = if (state.couple != null) "Open your couple profile" else "Find partner",
                onClick = if (state.couple != null) actions.onCoupleProfile else actions.onFindPartner
            )
        ) {
            Text(state.couple?.let { "You & ${it.partner.name.ifBlank { "your partner" }}" }
                ?: "Your space",
                style = B.title, color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() })
            Row( verticalAlignment = Alignment.CenterVertically) {
                Text(
                    state.couple?.let { occasion.label(it) } ?: "Find partner",
                    color = ink.copy(alpha = .76f),
                    style = B.caption,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Icon(
                    Icons.Outlined.ChevronRight,
                    null,
                    Modifier.size(14.dp),
                    tint = ink.copy(alpha = .76f)
                )
            }
        }
    }
    val controls: @Composable () -> Unit = {
        Row {
            val count = state.notificationUnreadCount ?: 0
            IconButton(
                onClick = actions.onNotifications,
                modifier = Modifier.semantics {
                    contentDescription =
                        if (count > 0) "Notifications, $count unread" else "Notifications"
                }) {
                BadgedBox(badge = { if (count > 0) Badge(containerColor = B.accent) }) {
                    Icon(painterResource(Res.drawable.between_bell), null, Modifier.size(22.dp),ink)
                }
            }
            val messages = state.couple?.unreadMessageCount ?: 0
            IconButton(if (state.couple == null) actions.onFindPartner else actions.onChat) {
                BadgedBox(badge = {
                    if (messages > 0) Badge(containerColor = B.accent,contentColor = com.srisu.srisu.theme.LightHomeSpace.ink,
                        modifier = Modifier.clearAndSetSemantics {}) {
                        Text(if (messages > 99) "99+" else messages.toString())
                    }
                }) {
                    Icon(painterResource(Res.drawable.between_chat),
                        when (messages) {
                            0 -> "Chat"
                            1 -> "Chat, 1 unread message"
                            else -> "Chat, $messages unread messages"
                        },Modifier.size(23.dp),ink)
                }
            }
        }
    }
    if (largeText) Column(Modifier.fillMaxWidth()) {
        identity(Modifier.fillMaxWidth())
        Box(Modifier.align(Alignment.End)) { controls() }
    } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        identity(Modifier.weight(1f))
        controls()
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.homeItem(
    key: String, inset: androidx.compose.ui.unit.Dp, content: @Composable () -> Unit
) {
    item(key) { Column(Modifier.fillMaxWidth().padding(horizontal = inset).padding(bottom = 12.dp)) { content() } }
}

/** Balance the actual text; decoration yields its column when it would force a long paragraph.
 * Uses Satoshi glyph metrics on each platform, without demo-specific breaks or character limits. */
@Composable
internal fun QuestionPrompt(question: String, artSize: androidx.compose.ui.unit.Dp?) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = LocalDensity.current
    val style =
        MaterialTheme.typography.headlineMedium.copy(lineBreak = androidx.compose.ui.text.style.LineBreak.Simple)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val fullWidth = with(density) { maxWidth.roundToPx() }.coerceAtLeast(1)
        val artWidth = artSize?.let { with(density) { (it + 10.dp).roundToPx() } } ?: 0
        val showArt = remember(question, fullWidth, artWidth, style, density.fontScale, measurer) {
            artWidth > 0 && fullWidth > artWidth && measurer.measure(
                question, style,
                constraints = androidx.compose.ui.unit.Constraints(maxWidth = fullWidth - artWidth)
            ).lineCount <= 3
        }
        val available = fullWidth - if (showArt) artWidth else 0
        val width = remember(question, available, style, density.fontScale, measurer) {
            fun lines(px: Int) = measurer.measure(
                question,
                style,
                constraints = androidx.compose.ui.unit.Constraints(maxWidth = px)
            ).lineCount

            val count = lines(available)
            var low = available / 2;
            var high = available
            repeat(9) {
                if (low < high) {
                    val mid = (low + high) / 2; if (lines(mid.coerceAtLeast(1)) <= count) high =
                        mid else low = mid + 1
                }
            }
            high
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                Text(
                    question,
                    style = style,
                    modifier = Modifier.width(with(density) { width.toDp() })
                )
            }
            if (showArt) TogetherArt(Modifier.padding(start = 10.dp).size(artSize!!))
        }
    }
}

@Composable
internal fun TogetherArt(modifier: Modifier) {
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            fun friend(x: Float, width: Float, color: androidx.compose.ui.graphics.Color) {
                val path = Path().apply {
                    moveTo(x, size.height * .83f); cubicTo(
                    x + width * .1f,
                    size.height * .3f,
                    x + width * .85f,
                    size.height * .3f,
                    x + width,
                    size.height * .83f
                ); close()
                }
                drawPath(path, color)
                val eyeY = size.height * .63f
                val center = x + width * .5f
                drawCircle(H.artInk, 1.5.dp.toPx(), Offset(center - width * .1f, eyeY))
                drawCircle(H.artInk, 1.5.dp.toPx(), Offset(center + width * .1f, eyeY))
                drawArc(
                    H.artInk,
                    15f,
                    150f,
                    false,
                    Offset(center - width * .09f, eyeY + 2.dp.toPx()),
                    Size(width * .18f, size.height * .08f),
                    style = Stroke(1.5.dp.toPx())
                )
            }
            friend(0f, size.width * .62f, H.lavender)
            friend(size.width * .4f, size.width * .6f, H.peach)
            val corner = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx())
            val position = Offset(size.width * .57f, 0f)
            val bubble = Size(size.width * .4f, size.height * .27f)
            drawRoundRect(H.artPaper, position, bubble, corner)
            drawRoundRect(H.artLine, position, bubble, corner, style = Stroke(1.dp.toPx()))
            val tail = Path().apply {
                moveTo(
                    size.width * .65f,
                    bubble.height - 1.dp.toPx()
                ); lineTo(size.width * .65f, bubble.height + 6.dp.toPx()); lineTo(
                size.width * .74f,
                bubble.height - 1.dp.toPx()
            ); close()
            }
            drawPath(tail, H.artPaper)
            repeat(3) {
                drawCircle(
                    H.artInk,
                    1.6.dp.toPx(),
                    Offset(size.width * (.67f + it * .09f), bubble.height / 2)
                )
            }
        }
    }
}

@Composable
private fun ComingUp(
    c: HomeCoupleUi, load: HomeImageLoader,
    canAct: Boolean,
    actions: HomeActions,
    interactions: HomeInteractions,
    retry: () -> Unit,
    reminder: (Long) -> Unit,
    canIdea: Boolean,
    ideas: () -> Unit
) {
    val plan = c.featuredPlan
    when {
        c.plan is HomeSection.Loading -> HomeRowSkeleton()
        c.plan is HomeSection.Failed -> RetryRow("Plans couldn’t refresh.", retry)
        plan != null && plan.change == null && !plan.ended && (plan.response == "yes" || plan.state == "invited") -> {
            PlanTicket(plan, c, load, actions, reminder)
            if (plan.state == "invited") PlanActions(plan, c, canAct, actions, interactions)
        }
        plan != null -> PlanPanel(plan, c, canAct, actions, interactions, reminder)
        c.plan is HomeSection.Ready -> { // Older server/preview fallback; only claims data actually supplied.
            val value = c.plan.value
            Surface(
                onClick = { actions.onPlan(value.id) },
                shape = H.card,
                color = H.warm,
                contentColor = H.ink
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(18.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Outlined.CalendarToday, null, tint = H.blue)
                    Text(
                        value.title,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(Icons.Outlined.ChevronRight, null)
                }
            }
        }

        else -> when (val section = c.ideas) {
            HomeSection.Loading -> HomeRowSkeleton()
            HomeSection.Failed -> RetryRow("Shared ideas couldn’t refresh.", retry)
            else -> {
                val all = (section as? HomeSection.Ready)?.value?.items.orEmpty()
                val idea =
                    all.sortedWith(compareByDescending<DateIdea> { it.interestedBy.size > 1 }.thenBy { it.creator == c.account })
                        .firstOrNull()
                if (idea != null) {
                    IdeaPanel(idea, c, canIdea, actions, interactions)
                    TextButton(onClick = ideas) {
                        Text(
                            if (all.size > 1) "View both ideas" else "Other ideas",
                            color = H.muted
                        )
                    }
                } else Surface(shape = H.card, color = H.warm, contentColor = H.ink) {
                    Column(
                        Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.CalendarToday, null, tint = H.muted)
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Nothing planned yet",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    "Share an idea. Agree a time together later.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = H.muted
                                )
                            }
                        }
                        IdeaChoices(canIdea && c.ideasFresh, interactions.suggest)
                    }
                }
                if (!c.ideasFresh && section is HomeSection.Ready) RetryRow(
                    "Ideas haven’t refreshed. Retry before responding.",
                    retry
                )
            }
        }
    }
    if (plan != null && !c.planFresh) RetryRow(
        "Plan hasn’t refreshed. Open it to check the latest details.",
        retry
    )
}

@Composable
private fun PlanPanel(
    plan: Plan,
    c: HomeCoupleUi,
    canAct: Boolean,
    actions: HomeActions,
    interactions: HomeInteractions,
    reminder: (Long) -> Unit
) {
    val zone = TimeZone.currentSystemDefault()
    val today = runCatching {
        plan.instant.toLocalDateTime(zone).date == Clock.System.now().toLocalDateTime(zone).date
    }.getOrDefault(false)
    val elapsed = plan.instant <= Clock.System.now()
    val incoming = plan.allows("accept", c.account)
    val waiting = plan.state in listOf("invited", "change_proposed") && plan.proposedBy == c.account
    Surface(
        shape = H.card,
        color = if (today && plan.response == "yes") H.lilac else H.warm,
        contentColor = H.ink
    ) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().clip(H.card).clickable { actions.onPlan(plan.id) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Outlined.CalendarToday, null, Modifier.size(28.dp), tint = H.blue)
                Column(Modifier.weight(1f)) {
                    Text(
                        when {
                            incoming -> "${c.partner.name} asked: ${plan.change?.title ?: plan.title}"; waiting -> "Waiting on ${c.partner.name}"; today -> "${if (elapsed) "Earlier today" else "Today"} · ${plan.title}"; else -> plan.title
                        }, style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        "${shortPlanTime(plan.change?.startsAt ?: plan.startsAt)} · ${
                            when {
                                incoming -> "Your reply"; waiting -> plan.change?.title ?: plan.title; else -> "Both going"
                            }
                        }",
                        style = MaterialTheme.typography.bodySmall, color = H.muted
                    )
                    if (plan.timeZone != zone.id) Text(
                        "Your time · ${zone.id}",
                        style = MaterialTheme.typography.bodySmall,
                        color = H.muted
                    )
                    if (plan.response == "yes" && plan.change != null) Text(
                        "Agreed: ${plan.title} · ${
                            shortPlanTime(
                                plan.startsAt
                            )
                        }", style = MaterialTheme.typography.bodySmall, color = H.muted
                    )
                }
                Icon(Icons.Outlined.ChevronRight, null, Modifier.size(20.dp), tint = H.muted)
            }
            when {
                incoming || waiting -> PlanActions(plan, c, canAct, actions, interactions)
                today -> SpaceButton(
                    if (elapsed) "Open plan" else "Remind me",
                    { if (elapsed) actions.onPlan(plan.id) else reminder(plan.id) },
                    dark = true,
                    icon = Icons.Outlined.Schedule
                )
            }
        }
    }
}

@Composable
private fun PlanActions(plan: Plan, c: HomeCoupleUi, canAct: Boolean, actions: HomeActions, interactions: HomeInteractions) {
    if (plan.allows("accept", c.account)) AdaptiveActions {
        SpaceButton("I’m in", { interactions.accept(plan) },dark = true,enabled = canAct && c.planFresh,modifier = Modifier.weight(1f))
        SpaceButton("Another day", { actions.onEditPlan(plan.id) },modifier = Modifier.weight(1f))
    } else if (plan.proposedBy == c.account) AdaptiveActions {
        SpaceButton("👋 Nudge in chat", { actions.onDraft("nudge") },modifier = Modifier.weight(1f))
        SpaceButton("Edit", { actions.onEditPlan(plan.id) },modifier = Modifier.weight(1f))
    }
}

@Composable
private fun IdeaPanel(
    idea: DateIdea,
    c: HomeCoupleUi,
    canAct: Boolean,
    actions: HomeActions,
    interactions: HomeInteractions
) {
    val mine = idea.creator == c.account
    val interested = c.account in idea.interestedBy
    val mutual = idea.interestedBy.size > 1
    Surface(shape = H.card, color = H.warm, contentColor = H.ink) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                if (mutual) "You both like this idea" else "An idea for later",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                if (mine) "Your idea: ${idea.title}" else "${c.partner.name} is up for ${idea.title.lowercase()}",
                style = MaterialTheme.typography.bodyMedium,
                color = H.muted
            )
            AdaptiveActions {
                if (mutual) SpaceButton(
                    "Pick a time",
                    { actions.onIdeaPlan(idea.id) },
                    dark = true,
                    enabled = canAct && c.ideasFresh,
                    modifier = Modifier.weight(1f)
                )
                else if (!mine) SpaceButton(
                    "Me too",
                    { interactions.idea(idea, true, false) },
                    dark = true,
                    enabled = canAct && c.ideasFresh,
                    modifier = Modifier.weight(1f)
                )
                else SpaceButton(
                    "Waiting for a reply",
                    {},
                    enabled = false,
                    modifier = Modifier.weight(1f)
                )
                SpaceButton(
                    if (mine) "Withdraw idea" else if (interested) "Undo interest" else "Open chat",
                    {
                        if (mine) interactions.idea(
                            idea,
                            false,
                            true
                        ) else if (interested) interactions.idea(
                            idea,
                            false,
                            false
                        ) else actions.onChat()
                    },
                    white = true, enabled = canAct && c.ideasFresh, modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun IdeaChoices(enabled: Boolean, choose: (String) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf(
            "coffee" to "☕ Coffee",
            "walk" to "🚶 Walk",
            "movie" to "🎬 Movie"
        ).forEach { (key, title) ->
            SpaceButton(title, { choose(key) }, white = true, enabled = enabled)
        }
    }
}

@Composable
private fun Unpaired(state: HomeUiState, actions: HomeActions, retry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 20.dp),horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(state.invitation?.let { if (it.incoming) "${it.name} invited you" else "An invitation for ${it.name}" }
            ?: "Bring your partner in",style = B.title,textAlign = TextAlign.Center)
        Text(state.invitation?.let { if (it.incoming) "Review the invitation before connecting."
            else "Waiting for them to accept. You can review or cancel your invitation." }
            ?: "Share private Moments, answer a daily question and make plans together.",
            style = MaterialTheme.typography.bodyMedium,color = H.muted,textAlign = TextAlign.Center)
        if (state.invitationsLoading) Text("Checking invitations…",style = B.caption)
        if (state.invitationsFailed) RetryRow("Invitations couldn’t refresh. Review them or try again.",retry)
        SpaceButton(if (state.invitation != null) "Review invitation" else "Find your partner",
            if (state.invitation != null) actions.onInvitations else actions.onFindPartner,
            dark = true,icon = Icons.AutoMirrored.Outlined.ArrowForward)
        TextButton(actions.onExplore) { Text("Explore public Moments") }
    }
}

@Composable
internal fun SpaceSection(
    title: String,
    action: String? = null,
    click: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (LocalDensity.current.fontScale > 1.3f) Column {
            Text(
                title,
                style = B.section,
                modifier = Modifier.semantics { heading() })
            action?.let {
                TextButton(
                    onClick = click,
                    contentPadding = PaddingValues(0.dp)
                ) { Text("$it →", style = B.label, color = H.ink) }
            }
        } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                style = B.section,
                modifier = Modifier.weight(1f).semantics { heading() })
            action?.let {
                TextButton(
                    onClick = click,
                    contentPadding = PaddingValues(start = 8.dp)
                ) { Text("$it →", style = B.label, color = H.ink) }
            }
        }
        content()
    }
}

@Composable
internal fun PersonAvatar(
    person: HomePersonUi,
    load: HomeImageLoader,
    size: androidx.compose.ui.unit.Dp
) {
    if (person.photoUrl != null) HomeAvatar(person.photoUrl, load, size, person.name)
    else Box(
        Modifier.size(size).background(H.lilac, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            displayInitial(person.name),
            style = B.label,
            color = H.purple
        )
    }
}

@Composable
internal fun CoupleMini(c: HomeCoupleUi, load: HomeImageLoader) {
    Row(
        Modifier.heightIn(min = 44.dp),
        horizontalArrangement = Arrangement.spacedBy((-9).dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        c.moments.take(2).forEach {
            Box(
                Modifier.border(2.dp, H.paper, CircleShape).padding(2.dp)
            ) { PersonAvatar(it.person, load, 25.dp) }
        }
    }
}

@Composable
internal fun RetryRow(message: String, retry: () -> Unit) {
    Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
        Text(message, style = MaterialTheme.typography.bodyMedium, color = H.muted)
        TextButton(onClick = retry, contentPadding = PaddingValues(0.dp)) {
            Text(
                "Try again",
                color = H.purple
            )
        }
    }
}

@Composable
private fun AdaptiveActions(content: @Composable FlowRowScope.() -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = if (LocalDensity.current.fontScale > 1.3f) 1 else 2,
        content = content
    )
}

@Composable
internal fun SpaceButton(
    label: String,
    click: () -> Unit,
    modifier: Modifier = Modifier,
    dark: Boolean = false,
    white: Boolean = false,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    Button(
        onClick = click,
        enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp),
        shape = H.pill,
        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 11.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (dark) H.ink else if (white) H.paper else H.warm,
            contentColor = if (dark) H.paper else H.ink,
            disabledContainerColor = H.warm,
            disabledContentColor = H.muted
        )
    ) {
        icon?.let {
            if (it == Icons.Outlined.Lock) Icon(painterResource(Res.drawable.between_lock), null, Modifier.size(15.dp))
            else Icon(it, null, Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

private fun shortPlanTime(value: String): String = runCatching {
    val d = Instant.parse(value).toLocalDateTime(TimeZone.currentSystemDefault())
    "${
        d.dayOfWeek.name.take(3).lowercase().replaceFirstChar(Char::uppercase)
    } ${d.day} · ${d.hour.toString().padStart(2, '0')}:${d.minute.toString().padStart(2, '0')}"
}.getOrDefault("Check date and time")
