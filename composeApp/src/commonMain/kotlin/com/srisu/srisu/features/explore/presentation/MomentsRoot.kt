package com.srisu.srisu.features.explore.presentation

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import com.srisu.srisu.core.identity.partnerDisplayName
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.srisu.srisu.core.data.remote.NetworkAPIResult
import com.srisu.srisu.features.chat.matrix.*
import com.srisu.srisu.features.moments.data.MomentCouple
import com.srisu.srisu.features.moments.navigation.*
import com.srisu.srisu.features.moments.presentation.*
import com.srisu.srisu.navigation.*
import com.srisu.srisu.navigation.graph.ChatNav
import com.srisu.srisu.navigation.graph.ProfileNav
import com.srisu.srisu.navigation.navhost.*
import com.srisu.srisu.features.coupleprofile.navigation.CoupleProfileDestination
import com.srisu.srisu.theme.*
import kotlinx.coroutines.CancellationException
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import srisu.composeapp.generated.resources.*

@Composable internal fun MomentsRoot(nav: AppNavigator) {
    val access by koinInject<CoupleAccessCoordinator>().state.collectAsStateWithLifecycle()
    val member = access as? CoupleAccess.Ready
    val couple = member?.coupleId
    val home = koinViewModel<HomeMomentsViewModel>()
    val state by home.state.collectAsStateWithLifecycle()
    var active by remember(home) { mutableStateOf(false) }
    MomentLifecycle { visible ->
        home.visible(visible)
        active = visible
    }
    val connected = state.currentCouple(couple)
    val chatUnread = if (couple != null) rememberUnreadCount(member) else null
    val connect = { nav.open(ChatNav.PartnerFlow) }
    val create = { if (couple == null) connect() else nav.open(MomentComposerDestination(couple)) }
    val partner = connected?.members?.firstOrNull { it.id != state.home?.user?.id }
    val label = partnerDisplayName(partner?.id ?: member?.members?.firstOrNull { it != member.stamp.accountId },
        partner?.name?.ifBlank { "your partner" } ?: "your partner", couple)
    ExploreScreen(
        partnerName = if (couple == null) null else label,
        onShare = { owner, id ->
            if (couple == null) connect()
            else nav.open(ChatNav.CoupleConversation(origin="publicMoment", momentId=id, momentCoupleId=owner))
        },
        onAppreciate = { owner, id -> nav.open(MomentViewerDestination(id, owner, appreciate=true)) },
        startOnOurs = couple != null,
        onBack = nav::back,
        onPreferences = { nav.open(ProfileNav.EditProfileDetails) },
        onMoment = { nav.open(MomentViewerDestination(coupleId = it)) },
        onProfile = { nav.open(CoupleProfileDestination(it)) },
        onDiscover = { id, moment -> nav.open(MomentViewerDestination(moment, id, discover = true)) },
        onOpenMoment = { id, moment -> nav.open(MomentViewerDestination(momentId = moment, coupleId = id)) },
        onChat = { nav.openMomentsChat(couple != null) },
        onCreate = create,
        unreadCount = chatUnread,
        unseen = connected?.members.orEmpty().any { it.unseenCount > 0 },
        onTab = nav::selectBottomDestination,
        youTwo = {
            Column(Modifier.fillMaxSize().padding(horizontal=16.dp).padding(top=10.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                when {
                    couple == null -> {
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                            verticalArrangement=Arrangement.spacedBy(12.dp,Alignment.CenterVertically),horizontalAlignment=Alignment.CenterHorizontally) {
                            Image(painterResource(Res.drawable.between_stamp),null,Modifier.size(84.dp))
                            Text("Make room for two",style=ExploreTokens.subhead)
                            Text("Connect with your partner to exchange private Moments. You can still browse Discover.",
                                textAlign=androidx.compose.ui.text.style.TextAlign.Center,color=MaterialTheme.colorScheme.onSurfaceVariant)
                            Button(onClick = connect) { Text("Find partner") }
                        }
                    }
                    else -> YouTwoPane(state, couple, active, home::refresh) { current, user ->
                        TogetherMoments(current, user, home, create,
                            onReply = { id ->
                                nav.open(ChatNav.CoupleConversation(origin="moment", momentId=id, momentCoupleId=couple))
                            },
                            onChat = { nav.openMomentsChat(true) },
                            onOpen = { creator, id ->
                                nav.open(MomentViewerDestination(momentId=id, coupleId=couple, creatorId=creator))
                            })
                    }
                }
            }
        })
}

private fun HomeMomentsState.currentCouple(id: Long?) = home?.couple?.takeIf { fresh && it.id == id }

@Composable
internal fun YouTwoPane(
    state: HomeMomentsState, coupleId: Long, active: Boolean, retry: () -> Unit,
    content: @Composable (MomentCouple, Long) -> Unit,
) {
    val current = state.currentCouple(coupleId)
    val user = state.home?.user
    when {
        current != null && user != null -> content(current, user.id)
        // A newly composed or returning tab can draw before ON_RESUME starts its request.
        !active || state.loading || (!state.fresh && state.error == null) ->
            Column(Modifier.fillMaxSize().padding(bottom=56.dp).semantics {contentDescription="Loading Moments"},
                verticalArrangement=Arrangement.spacedBy(12.dp)) {
                repeat(2) {
                    Box(Modifier.fillMaxWidth().weight(1f).background(MaterialTheme.colorScheme.surfaceContainer,ExploreTokens.coverShape))
                }
            }
        else -> MomentError(state.error ?: "Refresh to see your Moments.", retry)
    }
}

/** A summary observer never marks a message read or takes over the active conversation. */
@Composable private fun rememberUnreadCount(member: CoupleAccess.Ready): Int? {
    val resolver = koinInject<CurrentCoupleRoomResolver>()
    val matrix = koinInject<MatrixChatRepository>()
    var visible by remember { mutableStateOf(false) }
    MomentLifecycle { visible = it }
    val count by key(member.stamp, member.coupleId) { produceState<Int?>(null, visible) {
        value = null
        if (!visible) return@produceState
        val owner = MatrixChatRoomOwner()
        try {
            val id = (resolver.resolve() as? NetworkAPIResult.Success)?.response ?: return@produceState
            matrix.openSummary(id, owner)
            matrix.observeRoom(id).collect { room ->
                value = room.unreadMessageCount.takeIf {
                    room.accountId == member.stamp.accountId && room.roomId == id &&
                        room.availability is MatrixChatAvailability.Ready && room.unread == true
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // A failed badge lookup must never disable opening Chat.
            value = null
        } finally {
            matrix.closeSummary(owner)
        }
    } }
    return count.takeIf { visible }
}

@Composable internal fun MomentsChatButton(unreadCount: Int?, onClick: () -> Unit) {
    val count = unreadCount ?: 0
    val description = when {
        count > 99 -> "Chat, more than 99 unread messages"
        count > 1 -> "Chat, $count unread messages"
        count == 1 -> "Chat, 1 unread message"
        else -> "Chat"
    }
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        IconButton(onClick = onClick, modifier = Modifier.fillMaxSize()) {
            Icon(painterResource(Res.drawable.discover_chat), description, Modifier.size(20.dp))
        }
        // Keep the badge outside the button's circular ripple clip.
        if (count > 0) {
            Badge(Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 2.dp)
                .clearAndSetSemantics {}, containerColor = HomeSpace.orange, contentColor = HomeSpace.paper) {
                Text(if (count > 99) "99+" else count.toString(), maxLines = 1)
            }
        }
    }
}

@Composable internal fun MomentsHeader(selected: String, unreadCount: Int?, unseen: Boolean,
    onCreate: () -> Unit, onChat: () -> Unit, onSelect: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val short = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() < 420.dp }
    val tabs: @Composable (Modifier) -> Unit = { modifier ->
        Row(modifier.selectableGroup(), verticalAlignment=Alignment.CenterVertically) {
            listOf("ours" to "You two", "faves" to "Faves", "global" to "Discover").forEach { (id, label) ->
                val current = selected == id
                Box(Modifier.weight(1f).heightIn(min=48.dp)
                    .selectable(current, role=Role.Tab) { onSelect(id) }, contentAlignment=Alignment.Center) {
                    Row(Modifier.padding(vertical=10.dp), verticalAlignment=Alignment.CenterVertically) {
                        if (LocalDensity.current.fontScale <= 1.25f) {
                            val icon = when(id) {
                                "ours" -> if(current) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder
                                "global" -> Icons.Outlined.Explore
                                else -> if(current) Icons.Outlined.Star else Icons.Outlined.StarBorder
                            }
                            Icon(icon,null,Modifier.size(17.dp),tint=if(current) colors.onSurface else colors.onSurfaceVariant)
                            Spacer(Modifier.width(5.dp))
                        }
                        Text(label, style=ExploreTokens.topicStyle, fontWeight=if(current) FontWeight.Bold else FontWeight.Medium,
                            color=if(current) colors.onSurface else colors.onSurfaceVariant)
                        if (id == "ours" && unseen) Box(Modifier.padding(start=4.dp).size(6.dp)
                            .background(HomeSpace.orange,CircleShape).semantics {contentDescription="New Moments"})
                    }
                    if (current) Box(Modifier.align(Alignment.BottomCenter).width(60.dp).height(3.dp)
                        .background(ExploreTokens.flame, MaterialTheme.shapes.pill))
                }
            }
        }
    }
    Column(Modifier.padding(horizontal=10.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            if (short) tabs(Modifier.weight(1f))
            else Text("Moments", Modifier.weight(1f).padding(start=10.dp).semantics {heading()},
                style=MaterialTheme.typography.headlineSmall, fontWeight=FontWeight.Bold)
            IconButton(onClick=onCreate) {
                Icon(painterResource(Res.drawable.discover_plus), "New Moment", Modifier.size(21.dp))
            }
            MomentsChatButton(unreadCount, onChat)
        }
        if (!short) tabs(Modifier.fillMaxWidth())
        HorizontalDivider(color=colors.outlineVariant.copy(alpha=.5f))
    }
}
