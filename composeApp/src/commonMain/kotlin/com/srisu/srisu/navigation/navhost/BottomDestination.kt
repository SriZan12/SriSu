package com.srisu.srisu.navigation.navhost

import org.jetbrains.compose.resources.DrawableResource
import srisu.composeapp.generated.resources.*
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import com.srisu.srisu.navigation.graph.ChatNav
import com.srisu.srisu.navigation.graph.HomeNavigation
import com.srisu.srisu.navigation.graph.ProfileNav
import com.srisu.srisu.navigation.graph.Route
import com.srisu.srisu.navigation.AppNavigator

fun AppNavigator.selectBottomDestination(destination: BottomDestination) = switchTab(destination.route)

internal fun AppNavigator.openMomentsChat(linked: Boolean) =
    open(if (linked) ChatNav.CoupleConversation(origin = "moments") else ChatNav.PartnerFlow)

enum class BottomDestination(val icon: DrawableResource, val label: String, val route: Route) {
    HOME(Res.drawable.discover_home, "Home", HomeNavigation.Home),
    QUESTIONS(Res.drawable.discover_questions, "Questions", HomeNavigation.Questions),
    MOMENTS(Res.drawable.discover_moments, "Moments", HomeNavigation.Explore),
    PROFILE(Res.drawable.discover_profile, "Profile", ProfileNav.EditProfile);

    companion object {
        fun fromDestination(destination: NavDestination?): BottomDestination? {
            return when {
                destination?.hasRoute<HomeNavigation.Home>() == true -> HOME
                destination?.hasRoute<ProfileNav.EditProfile>() == true -> PROFILE
                destination?.hasRoute<HomeNavigation.Questions>() == true -> QUESTIONS
                destination?.hasRoute<HomeNavigation.Explore>() == true -> MOMENTS
                else -> null
            }
        }
    }
}
