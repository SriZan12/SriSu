package com.srisu.srisu.di

import com.srisu.srisu.features.chat.matrix.MatrixChatEntryViewModel
import com.srisu.srisu.features.chat.matrix.presentation.SecureChatViewModel
import com.srisu.srisu.features.chat.presentation.findpartner.vm.FindPartnerViewModel
import com.srisu.srisu.features.home.connection.presentation.coupleconnection.vm.CoupleConnectionViewModel
import com.srisu.srisu.features.home.profile.presentation.vm.EditProfileViewModel
import com.srisu.srisu.features.home.profile.presentation.vm.ProfileViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val mainModule = module {
    viewModel { com.srisu.srisu.features.settings.SettingsViewModel(get(), get(), get(), get<com.srisu.srisu.navigation.CoupleAccessCoordinator>()::retry) }
    viewModel { com.srisu.srisu.features.notifications.NotificationInboxViewModel(get(), get()) }
    viewModel { com.srisu.srisu.features.plans.presentation.PlanViewModel(get(), get(), get(), get(), get(), get(), get()) }
    viewModel { com.srisu.srisu.features.plans.presentation.HomePlansViewModel(get(), get()) }
    viewModel { com.srisu.srisu.features.challenges.presentation.ChallengeViewModel(get(), get(), get(), get()) }
    viewModel { com.srisu.srisu.features.challenges.presentation.HomeChallengesViewModel(get(), get()) }
    viewModel { com.srisu.srisu.features.sparks.presentation.SparkViewModel(get(), get(), get(), get()) }
    viewModel { com.srisu.srisu.features.sparks.presentation.HomeSparksViewModel(get(), get()) }
    viewModel { com.srisu.srisu.features.moments.presentation.HomeMomentsViewModel(get(), get()) }
    viewModel { com.srisu.srisu.features.home.dashboard.vm.HomeViewModel(get(), get(), get(), get(), sparks = get(), statuses = get(), ideas = get(), matrix = get(), resolver = get(), connections = get(), apiOrigin = get<com.srisu.srisu.core.config.ApiEnvironment>().baseUrl, profiles = get(), reminders = get()) }
    viewModel { com.srisu.srisu.features.moments.presentation.MomentComposerViewModel(get(), get()) }
    viewModel { com.srisu.srisu.features.moments.presentation.MomentViewerViewModel(get(), get()) }
    viewModel { com.srisu.srisu.features.moments.presentation.MomentNoteViewModel(get(), get()) }
    viewModel { com.srisu.srisu.features.plans.presentation.DateIdeaViewModel(get(), get()) }
    viewModel { com.srisu.srisu.features.explore.presentation.PublicFollowViewModel(get(), get()) }
    viewModel { com.srisu.srisu.features.explore.presentation.DiscoverViewerViewModel(get(), get()) }
    viewModel { com.srisu.srisu.features.explore.presentation.ExploreViewModel(get(), get(), get(), get(), get()) }
    viewModel { com.srisu.srisu.features.coupleprofile.presentation.LivingProfileViewModel(get(), get()) }
    viewModel { com.srisu.srisu.features.coupleprofile.presentation.CoupleProfileViewModel(get(), get(), get(), get(), get()) }


    viewModel { ProfileViewModel(get()) }

    viewModel {
        EditProfileViewModel(
            profileRepository = get(),
            connectivityObserver = get(),
            sessionStorage = get()
        )
    }


    viewModel {
        FindPartnerViewModel(
            connectionRepository = get(),
            sessionStorage = get(),
            lifetime = get(),
        )
    }

    viewModel {
        CoupleConnectionViewModel(
             connectionRepository = get()
        )
    }

    viewModel {
        SecureChatViewModel(repository = get(), partners = get(), storage = get(), sessions = get(), moments = get(), plans = get())
    }

    viewModel { MatrixChatEntryViewModel(resolver = get(), sessions = get()) }
}
