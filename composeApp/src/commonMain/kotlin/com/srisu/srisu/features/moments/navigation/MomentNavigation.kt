package com.srisu.srisu.features.moments.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.navigation.NavController
import com.srisu.srisu.features.explore.presentation.DiscoverViewer
import com.srisu.srisu.features.explore.presentation.ExploreViewModel
import com.srisu.srisu.navigation.graph.HomeNavigation
import org.koin.compose.viewmodel.koinViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.srisu.srisu.navigation.AppNavigator
import com.srisu.srisu.navigation.graph.Route
import com.srisu.srisu.navigation.graph.ChatNav
import com.srisu.srisu.features.moments.presentation.*
import kotlinx.serialization.Serializable

@Serializable data class MomentComposerDestination(val coupleId: Long): Route
@Serializable data class MomentViewerDestination(val momentId: Long?=null,val coupleId: Long?=null,val creatorId: Long?=null,val appreciate:Boolean=false,val discover:Boolean=false): Route
@Serializable data class MomentNoteDestination(val noteId: Long): Route

fun NavGraphBuilder.momentGraph(controller: NavController) {
    composable<MomentNoteDestination> { entry ->
        val route=entry.toRoute<MomentNoteDestination>(); val nav=AppNavigator(controller,entry)
        if(route.noteId<=0) com.srisu.srisu.navigation.NavigationUnavailable(nav::back)
        else MomentNoteScreen(route.noteId,nav::back)
    }
    composable<MomentComposerDestination> { entry ->
        val route=entry.toRoute<MomentComposerDestination>();val nav=AppNavigator(controller,entry)
        if(route.coupleId<=0) com.srisu.srisu.navigation.NavigationUnavailable(nav::back)
        else MomentComposerScreen(route.coupleId,nav::back,{nav.replace(MomentViewerDestination(it,route.coupleId))})
    }
    composable<MomentViewerDestination> {entry->
        val route=entry.toRoute<MomentViewerDestination>();val nav=AppNavigator(controller,entry)
        if((route.momentId==null && route.coupleId==null) || listOfNotNull(route.momentId,route.coupleId,route.creatorId).any {it<=0}) com.srisu.srisu.navigation.NavigationUnavailable(nav::back)
        else {
            val parent = remember(entry) {
                if (route.discover) runCatching { controller.getBackStackEntry(HomeNavigation.Explore) }.getOrNull() else null
            }
            val show: @Composable (Long?, Long?, MomentViewerViewModel?) -> Unit = { id, couple, viewer ->
                MomentViewerScreen(id, couple, route.creatorId, nav::back,
                    { ref -> nav.open(ChatNav.CoupleConversation(origin=if(ref.publicShare) "publicMoment" else "moment",momentId=ref.id,momentCoupleId=ref.couple)) },
                    vm=viewer ?: koinViewModel(), appreciate=route.appreciate, discover=viewer != null,
                    onProfile={ nav.open(com.srisu.srisu.features.coupleprofile.navigation.CoupleProfileDestination(it)) })
            }
            if (parent != null && route.momentId != null && route.coupleId != null) {
                val gallery = koinViewModel<ExploreViewModel>(viewModelStoreOwner = parent)
                DiscoverViewer(gallery, route.coupleId, route.momentId) { target, viewer ->
                    show(target.moment, target.couple, viewer)
                }
            } else show(route.momentId, route.coupleId, null)
        }
    }
}
