package com.srisu.srisu.features.sparks.presentation

import androidx.compose.runtime.*
import androidx.compose.ui.backhandler.BackHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.srisu.srisu.features.couplechat.presentation.ProtectConversation
import com.srisu.srisu.features.moments.presentation.MomentLifecycle
import com.srisu.srisu.features.sparks.data.SparkSession
import kotlinx.serialization.Serializable
import org.koin.compose.viewmodel.koinViewModel

@Serializable enum class QuestionPage { HOME, HISTORY, SEARCH, TOPIC, PREVIEW, INTIMACY }

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable fun SparkScreen(
    id: String?, onBack: () -> Unit, onChat: () -> Unit,
    vm: SparkViewModel = koinViewModel(), page: QuestionPage = QuestionPage.HOME,
    selection: String? = null, tab: Boolean = false,
    onNavigate: (QuestionPage, String?) -> Unit = { _, _ -> },
    onSession: ((String) -> Unit)? = null,
    onConnect: () -> Unit = {}, onInvitations: () -> Unit = {},
    onBrowse: () -> Unit = onBack,
    onFollow: (SparkSession) -> Unit = { onChat() },
    onChatSession: ((SparkSession?) -> Unit)? = null,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(id) { vm.open(id, daily = page == QuestionPage.HOME) }
    MomentLifecycle(vm::visible)
    ProtectConversation()
    BackHandler(enabled = state.recovery.open) { vm.closeRecovery() }
    if (state.recovery.open) {
        SparkRecoveryContent(state.recovery, state.secure, vm::closeRecovery, vm::generateRecoveryKey,
            vm::recoverExisting, vm::recoveryKey, vm::recoveryConfirmation, vm::enableRecovery,
            vm::unlockRecovery, vm::backupRecovery, vm::openRecovery)
        return
    }
    SparkContent(state, onBack, { if (onChatSession != null) onChatSession(state.session) else onChat() },
        { vm.refresh() }, vm::startSpark, vm::draft, vm::submit, { if (state.session != null) vm.skip() else (state.home?.active ?: state.daily?.session)?.id?.let(vm::skipDaily) },
        onSession ?: vm::openSession, onBrowse, vm::publishCard, vm::retryKeys, vm::openRecovery,
        page, selection, onNavigate, onConnect, onInvitations, tab, vm::selectQuestion, vm::moveQuestion,
        vm::pick, vm::guess, vm::preference, vm::replaceActive, onFollow)
}
