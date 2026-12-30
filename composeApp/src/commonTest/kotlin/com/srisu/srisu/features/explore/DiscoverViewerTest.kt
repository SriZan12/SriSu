@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
package com.srisu.srisu.features.explore

import androidx.lifecycle.viewModelScope
import com.srisu.srisu.core.data.remote.NetworkAPIResult
import com.srisu.srisu.features.explore.data.*
import com.srisu.srisu.features.explore.presentation.*
import com.srisu.srisu.features.moments.*
import com.srisu.srisu.features.moments.data.*
import com.srisu.srisu.features.moments.presentation.MomentViewerViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import kotlin.test.*

class DiscoverViewerTest {
    private val dispatcher = StandardTestDispatcher()
    @BeforeTest fun before() { Dispatchers.setMain(dispatcher) }
    @AfterTest fun after() { Dispatchers.resetMain() }

    @Test fun tapInMiddlePreservesOrderAndPaginatesOnceAcrossDuplicateBoundary() = runTest(dispatcher) {
        val source = FakeExplore()
        val vm = DiscoverViewerViewModel(source, MomentFixtures.sessions())
        try {
            val url = "https://local.invalid/?cursor=second"
            val gallery = ExploreState(global = ExploreFeed(listOf(3L, 2L, 1L).map { FakeExplore.card(it) }, next = url))
            source.page = ExplorePage(listOf(FakeExplore.card(1), FakeExplore.card(5)), next = url, serverTime = MomentFixtures.NOW)
            vm.start(gallery, 2L, 2L)
            assertEquals(1, vm.pages.value.initial)
            vm.more()
            vm.more()
            runCurrent()
            vm.more()
            runCurrent()
            assertEquals(listOf("global"), source.feeds)
            assertEquals(listOf(3L, 2L, 1L, 5L), vm.pages.value.items.map { it.couple })
        } finally { vm.viewModelScope.cancel() }
    }

    @Test fun missingGalleryRestoresTheSelectedMomentAlone() = runTest(dispatcher) {
        val vm = DiscoverViewerViewModel(FakeExplore(), MomentFixtures.sessions())
        try {
            vm.start(ExploreState(), 30, 14)
            assertEquals(listOf(DiscoverTarget(30, 14)), vm.pages.value.items)
        } finally { vm.viewModelScope.cancel() }
    }

    @Test fun changingCoupleDropsDraftAndMediaAndIgnoresLateLoads() = runTest(dispatcher) {
        val visits = mutableListOf<Long>()
        val source = object : FakeMoments() {
            fun post(id: Long) = MomentFixtures.partner.copy(
                id=id, couple=id+10, visibility="public", canReply=false,
                photos=List(2) { MomentFixtures.photo.copy(id=id*10+it, order=it) })
            override suspend fun get(id: Long): MomentResult<Moment> {
                if (id==2L) withContext(NonCancellable) { delay(100) }
                return NetworkAPIResult.Success(post(id))
            }
            override suspend fun viewed(id: Long): MomentResult<Moment> {
                visits += id
                return NetworkAPIResult.Success(post(id))
            }
            override suspend fun sequence(couple: Long, creator: Long?, cursor: String?): MomentResult<MomentPage> =
                NetworkAPIResult.Success(MomentPage(listOf(post(couple-10))))
        }
        val vm=MomentViewerViewModel(source,MomentFixtures.sessions())
        try {
            vm.openDiscover(1,11)
            vm.active(true)
            runCurrent()
            vm.move(1)
            runCurrent()
            vm.openDiscover(1,11)
            assertEquals(1,vm.state.value.photo)
            vm.note("for the first couple")
            vm.openDiscover(2,12)
            runCurrent()
            assertNull(vm.state.value.bytes)
            assertNull(vm.state.value.moment)
            assertEquals("",vm.state.value.note)
            vm.openDiscover(3,13)
            advanceTimeBy(200)
            runCurrent()
            assertEquals(3L, vm.state.value.moment?.id)
            assertEquals(0, vm.state.value.photo)
            assertTrue(vm.state.value.frames.all { it.momentId == 3L })
            assertTrue(visits.isEmpty())
            vm.presented()
            runCurrent()
            assertEquals(listOf(3L),visits)
        } finally { vm.viewModelScope.cancel() }
    }

    @Test fun warmingAPageFetchesOnlyAPreviewAndRetainsItDuringSlowPlaybackSetup() = runTest(dispatcher) {
        val images = mutableListOf<String>()
        var players = 0
        val media = MomentFixtures.photo.copy(previewUrl="poster", video=MomentVideoInfo("v", "ready"))
        val source = object : FakeMoments() {
            override suspend fun image(url: String): ByteArray {
                images += url
                if (url != "poster") delay(2_000)
                return MomentFixtures.image
            }
            override suspend fun playback(video: String): MomentResult<MomentPlayback> {
                players++
                return NetworkAPIResult.Success(MomentPlayback("https://api.example.invalid/test"))
            }
        }.apply {
            moment = NetworkAPIResult.Success(MomentFixtures.partner.copy(
                visibility="public", canReply=false, photos=listOf(media)))
        }
        val vm = MomentViewerViewModel(source, MomentFixtures.sessions())
        try {
            vm.focusDiscover(false)
            vm.openDiscover(8,3)
            vm.active(true)
            runCurrent()
            val poster = assertNotNull(vm.state.value.preview)
            vm.presented()
            assertEquals(0, source.views)
            assertEquals(0, players)
            assertEquals(listOf("poster"), images)
            vm.focusDiscover(true)
            advanceTimeBy(1_000)
            assertSame(poster, vm.state.value.preview)
            assertNull(vm.state.value.bytes)
            advanceTimeBy(1_100)
            assertSame(poster, vm.state.value.preview)
            assertNotNull(vm.state.value.bytes)
            assertEquals(1, players)
            vm.focusDiscover(false)
            vm.videoPresented(media.id)
            runCurrent()
            assertEquals(0, source.views)
            vm.focusDiscover(true)
            vm.videoPresented(media.id)
            runCurrent()
            assertEquals(1, source.views)
            vm.active(false)
            assertNull(vm.state.value.preview)
            assertNull(vm.state.value.bytes)
        } finally { vm.viewModelScope.cancel() }
    }

    @Test fun revokedNeighbourLosesItsPreviewAndCannotPromote() = runTest(dispatcher) {
        val source = FakeMoments().apply {
            moment = NetworkAPIResult.Success(MomentFixtures.partner.copy(
                visibility="public", canReply=false, photos=listOf(MomentFixtures.photo.copy(previewUrl="preview"))))
        }
        val vm = MomentViewerViewModel(source, MomentFixtures.sessions())
        try {
            vm.focusDiscover(false)
            vm.openDiscover(8,3)
            vm.active(true)
            runCurrent()
            assertNotNull(vm.state.value.preview)
            source.moment = MomentFixtures.failed(404)
            advanceTimeBy(30_001)
            vm.focusDiscover(true)
            runCurrent()
            assertNull(vm.state.value.preview)
            assertNull(vm.state.value.moment)
            assertEquals(0,source.views)
        } finally { vm.viewModelScope.cancel() }
    }
}
