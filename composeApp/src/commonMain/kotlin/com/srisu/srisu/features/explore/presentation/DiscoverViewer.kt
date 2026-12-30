package com.srisu.srisu.features.explore.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.srisu.srisu.core.data.remote.NetworkAPIResult
import com.srisu.srisu.core.session.SessionCoordinator
import com.srisu.srisu.features.explore.data.ExploreCard
import com.srisu.srisu.features.explore.data.ExploreSource
import com.srisu.srisu.features.moments.data.momentCursor
import com.srisu.srisu.features.moments.presentation.*
import com.srisu.srisu.theme.MomentPalette
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

internal data class DiscoverTarget(val couple: Long, val moment: Long)
internal data class DiscoverPages(
    val items: List<DiscoverTarget> = emptyList(),
    val initial: Int = 0,
    val retry: Boolean = false
)

private fun ExploreCard.target(): DiscoverTarget {
    val item = visiblePreviews.first()
    return DiscoverTarget(couple.id, item.id)
}

/** Keep this visit's order independent of gallery revalidation, saves and view receipts.
 * Keep no image bytes or captions. Detail access is always checked again on selection. */
internal class DiscoverViewerViewModel(
    private val source: ExploreSource, private val sessions: SessionCoordinator
) : ViewModel() {
    private val stamp = sessions.stamp()
    private val mutable = MutableStateFlow(DiscoverPages())
    val pages = mutable.asStateFlow()
    private var scope = "local"
    private var cursor: String? = null
    private var loading: Job? = null
    private val used = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            sessions.state.collect {
                if (it != stamp) {
                    loading?.cancel()
                    cursor = null
                    mutable.value = DiscoverPages()
                }
            }
        }
    }

    fun start(gallery: ExploreState, couple: Long, moment: Long) {
        if (sessions.stamp() != stamp || mutable.value.items.isNotEmpty()) return
        val feed = gallery.global
        val rows = feed.cards.map { it.target() }.distinctBy { it.couple }
        val index = rows.indexOfFirst { it.couple == couple && it.moment == moment }
        // A restored navigation entry may have lost its originating gallery.
        if (index < 0 || gallery.query.isNotBlank() || gallery.interestId != null) {
            mutable.value = DiscoverPages(listOf(DiscoverTarget(couple, moment)))
            return
        }
        scope = gallery.scope
        cursor = momentCursor(feed.next).takeUnless { feed.cursorStale }
        mutable.value = DiscoverPages(rows, index)
    }

    fun more() {
        val next = cursor ?: return
        if (loading?.isActive == true || sessions.stamp() != stamp) return
        mutable.value = mutable.value.copy(retry = false)
        loading = viewModelScope.launch {
            val response = source.feed("global", scope, next)
            if (sessions.stamp() != stamp) return@launch
            val page = (response as? NetworkAPIResult.Success)?.response
            if (page == null) {
                val status = (response as? NetworkAPIResult.Error)?.failure?.status
                if (status in listOf(401, 403, 404, 409, 410)) cursor = null
                else mutable.value = mutable.value.copy(retry = true)
                return@launch
            }
            used += next
            cursor = momentCursor(page.next)?.takeUnless { it in used }
            val before = mutable.value.items
            val appended = (before + page.results.map { it.target() }).distinctBy { it.couple }
            mutable.value = mutable.value.copy(items = appended, retry = appended.size == before.size && cursor != null)
        }
    }

}

@Composable internal fun DiscoverViewer(
    gallery: ExploreViewModel, couple: Long, moment: Long,
    queue: DiscoverViewerViewModel = koinViewModel(),
    content: @Composable (DiscoverTarget, MomentViewerViewModel) -> Unit
) {
    LaunchedEffect(queue) { queue.start(gallery.state.value, couple, moment) }
    val pages by queue.pages.collectAsStateWithLifecycle()
    var active by remember { mutableStateOf(false) }
    var blocked by remember { mutableStateOf(false) }
    MomentLifecycle { active = it }
    MomentSystemBars(lightTop = false, lightBottom = false)
    DiscoverPager(pages, active, !blocked, queue::more) { target ->
        // A pager item keeps its own authorization, pixels and layout while crossing
        // the selection boundary. Dispose its jobs with the item, not with the route.
        val owner = remember(target) {
            object : ViewModelStoreOwner { override val viewModelStore = ViewModelStore() }
        }
        DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
        val viewer = koinViewModel<MomentViewerViewModel>(viewModelStoreOwner = owner)
        val state by viewer.state.collectAsStateWithLifecycle()
        val selected = LocalDiscoverSelected.current
        SideEffect {
            viewer.focusDiscover(selected)
            if (selected) blocked = state.busy || state.notes != null
        }
        LaunchedEffect(target) { viewer.openDiscover(target.moment, target.couple) }
        MomentLifecycle(viewer::active)
        content(target, viewer)
    }
}

@Composable internal fun DiscoverPager(
    pages: DiscoverPages, active: Boolean, enabled: Boolean,
    more: () -> Unit, content: @Composable (DiscoverTarget) -> Unit
) {
    if (pages.items.isEmpty()) return
    val pager = rememberPagerState(initialPage = pages.initial) { pages.items.size }
    val selected = pager.settledPage
    LaunchedEffect(active, selected, pages.items.size) {
        if (active && selected >= pages.items.size - 3 && !pages.retry) more()
    }
    Box(Modifier.fillMaxSize().background(MomentPalette.night)) {
        VerticalPager(
            state = pager, modifier = Modifier.fillMaxSize().testTag("discover-pager"),
            key = { pages.items[it].couple }, userScrollEnabled = active && enabled,
            beyondViewportPageCount = 1,
            flingBehavior = PagerDefaults.flingBehavior(pager, snapAnimationSpec = momentGlide)
        ) { index ->
            // Limit preparation even when the pager prefetches further during a fling.
            if (kotlin.math.abs(index - selected) <= 1) {
                val focused = index == selected
                Box(if (focused) Modifier.fillMaxSize() else Modifier.fillMaxSize().clearAndSetSemantics {}) {
                    CompositionLocalProvider(
                        LocalMomentPageMoving provides pager.isScrollInProgress,
                        LocalDiscoverSelected provides focused
                    ) { content(pages.items[index]) }
                }
            }
        }
        if (pages.retry && selected == pages.items.lastIndex) {
            FilledTonalButton(more, Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(top = 64.dp)) {
                Text("Retry loading more")
            }
        }
    }
}
