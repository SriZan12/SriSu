package com.srisu.srisu.features.explore.presentation

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.srisu.srisu.core.data.remote.NetworkAPIResult
import com.srisu.srisu.core.identity.partnerDisplayName
import com.srisu.srisu.features.chat.matrix.*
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
    MomentLifecycle(home::visible)
    val connected = state.home?.couple?.takeIf { state.fresh && it.id == couple }
    val chatUnread = if (couple != null) rememberUnreadCount(member) else null
    val connect = { nav.open(ChatNav.PartnerFlow) }
    val create = { if (couple == null) connect() else nav.open(MomentComposerDestination(couple)) }
    ExploreScreen(
        onBack = nav::back,
        onPreferences = { nav.open(ProfileNav.EditProfileDetails) },
        onMoment = { nav.open(MomentViewerDestination(coupleId = it)) },
        onProfile = { nav.open(CoupleProfileDestination(it)) },
        onOpenMoment = { id, moment -> nav.open(MomentViewerDestination(momentId = moment, coupleId = id)) },
        onChat = { nav.openMomentsChat(couple != null) },
        onCreate = create,
        unreadCount = chatUnread,
        unseen = connected?.members.orEmpty().any { it.unseenCount > 0 },
        onTab = nav::selectBottomDestination,
        youTwo = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(MaterialTheme.spacing.gutter),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("You two", style = ExploreTokens.editorial())
                when {
                    couple == null -> {
                        Text("Connect with your partner to share Moments just between you two.")
                        Button(onClick = connect) { Text("Find partner") }
                    }
                    state.error != null -> MomentError(state.error!!, home::refresh)
                    connected == null && state.loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    connected == null -> MomentError("Refresh to see your Moments.", home::refresh)
                    else -> {
                        connected.members.sortedBy { it.id != state.home?.user?.id }.forEach { person ->
                            val own = person.id == state.home?.user?.id
                            val label = if (own) "You" else partnerDisplayName(person.id, person.name.ifBlank { "Your partner" }, couple)
                            val hasMoments = person.activeCount > 0
                            Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
                                .background(ExploreTokens.paper(MaterialTheme.colorScheme))
                                .clickable(enabled = hasMoments || own, role = Role.Button) {
                                    if (hasMoments) nav.open(MomentViewerDestination(coupleId = couple, creatorId = person.id))
                                    else create()
                                }.padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                GuardedMomentImage(person.photoUrl, home::image, null, Modifier.size(56.dp)
                                    .border(2.dp, if (person.unseenCount > 0) HomeSpace.orange else HomeSpace.line, CircleShape)
                                    .padding(4.dp).clip(CircleShape), avatar = true)
                                Column(Modifier.weight(1f)) {
                                    Text(label, style = MaterialTheme.typography.titleMedium)
                                    Text(when {
                                        person.unseenCount > 0 -> "${person.unseenCount} new"
                                        hasMoments -> "View Moments"
                                        own -> "Add a Moment"
                                        else -> "No Moments yet"
                                    }, style = MaterialTheme.typography.bodySmall, color = HomeSpace.muted)
                                }
                            }
                        }
                        Text("Moments disappear after 24 hours.", style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { nav.open(CoupleProfileDestination()) }) { Text("Our profile") }
                    }
                }
            }
        })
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

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun MomentsHeader(selected: String, unreadCount: Int?, unseen: Boolean,
    onCreate: () -> Unit, onChat: () -> Unit, onSelect: (String) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
        val narrow = maxWidth < 108.dp + 260.dp * LocalDensity.current.fontScale
        val tabs: @Composable () -> Unit = {
            Surface(shape = if (narrow) MaterialTheme.shapes.large else MaterialTheme.shapes.pill, color = ExploreTokens.paper(MaterialTheme.colorScheme), shadowElevation = 1.dp) {
                FlowRow(Modifier.padding(horizontal = 3.dp), horizontalArrangement = Arrangement.Center) {
                    ExploreTab("You two", selected == "ours", { onSelect("ours") }, dot = unseen)
                    ExploreTab("Faves", selected == "faves", { onSelect("faves") })
                    ExploreTab("Discover", selected == "global", { onSelect("global") })
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onCreate) {
                    Surface(shape = CircleShape, color = ExploreTokens.paper(MaterialTheme.colorScheme), shadowElevation = 1.dp) {
                        Icon(painterResource(Res.drawable.discover_plus), "New Moment", Modifier.padding(12.dp).size(20.dp))
                    }
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { if (!narrow) tabs() }
                MomentsChatButton(unreadCount, onChat)
            }
            if (narrow) tabs()
        }
    }
}
