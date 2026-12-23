package com.srisu.srisu.features.explore

import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.Density
import com.srisu.srisu.features.explore.data.*
import com.srisu.srisu.features.explore.presentation.*
import com.srisu.srisu.features.moments.MomentFixtures
import com.srisu.srisu.features.moments.presentation.HomeMomentsState
import com.srisu.srisu.theme.SriSuTheme
import kotlin.test.*

/** Native iOS Compose runtime. Text input here uses semantics, not UIKit keyboard automation. */
@OptIn(ExperimentalTestApi::class)
class ExploreIosInteractionTest {
    @Test fun firstFrameAndReturningFromError() = runSkikoComposeUiTest(size=Size(640f,1280f),density=Density(2f)) {
        var state by mutableStateOf(HomeMomentsState())
        var active by mutableStateOf(true)
        setContent { SriSuTheme {
            YouTwoPane(state, 3, active, { state = HomeMomentsState(loading = true) }) { _, _ ->
                androidx.compose.material3.Text("Gallery")
            }
        } }
        onNodeWithContentDescription("Loading Moments").assertIsDisplayed()
        onNodeWithText("Try again").assertDoesNotExist()
        runOnIdle { state = HomeMomentsState(error = "Offline") }
        onNodeWithText("Offline").assertIsDisplayed()
        runOnIdle { active = false }
        onNodeWithText("Try again").assertDoesNotExist()
        runOnIdle { active = true; state = HomeMomentsState(loading = true) }
        onNodeWithContentDescription("Loading Moments").assertIsDisplayed()
        runOnIdle { state = HomeMomentsState(home = MomentFixtures.home, fresh = true) }
        onNodeWithText("Gallery").assertIsDisplayed()
    }
    @Test fun resizeBothWays()=runSkikoComposeUiTest(size=Size(780f,1688f),density=Density(2f)) {
        setContent {SriSuTheme {ExploreRenderFixture("together")}}
        val handle=onNodeWithTag("two-sides-divider")
        val initial=handle.fetchSemanticsNode().boundsInRoot.top
        handle.performClick()
        waitForIdle()
        val after=handle.fetchSemanticsNode().boundsInRoot.top
        assertTrue(after < initial)
        handle.performTouchInput { swipe(center,center.copy(y=center.y+220f),durationMillis=450) }
        waitForIdle()
        assertTrue(handle.fetchSemanticsNode().boundsInRoot.top > after)
    }
    @Test fun searchSelectedMomentAndLibraryReturn()=runSkikoComposeUiTest(size=Size(780f,1688f),density=Density(2f)) {
        val card=FakeExplore.card(10).copy(couple=ExploreCouple(10,"Maya & Kiran"),isFaved=true,
            previews=listOf(FakeExplore.card(10).preview.copy(id=101),FakeExplore.card(10).preview.copy(id=102)))
        var state by mutableStateOf(ExploreState(active=true,global=ExploreFeed(listOf(card),loaded=true,fresh=true),
            faves=ExploreFeed(listOf(card),loaded=true,fresh=true),savedTotal=1,library=SavedLibrary(listOf(SavedCouple(10,card.couple,true,true)),loaded=true)))
        val actions=mutableListOf<String>()
        setContent {SriSuTheme {ExploreContent(state,{state=state.copy(section=it)},{},{},{},{state=state.copy(managing=it)},{},
            {_,_->},{},{},{},{},{MomentFixtures.image},onTab={},onChat={actions+="chat"},onQuery={state=state.copy(query=it)},onOpenMoment={id,moment->actions+="$id:$moment"})}}
        onNodeWithContentDescription("Search couples or interests").performClick()
        onNodeWithTag("explore-search").assertIsFocused().performTextInput("Hiking")
        assertEquals("Hiking",state.query)
        onNodeWithTag("explore-search").performImeAction()
        onNodeWithContentDescription("Go back").performClick()
        onNodeWithContentDescription("Faves").performClick()
        onNodeWithTag("explore-list").performScrollToNode(hasTestTag("moment-10-102"))
        onNodeWithTag("moment-10-102").performScrollTo().performClick()
        onNodeWithTag("explore-list").performScrollToIndex(0)
        assertEquals(listOf("10:102"),actions)
        onNodeWithContentDescription("Your Faves and followers").performClick()
        onNodeWithText("Your Faves · 1").assertIsDisplayed()
        onNodeWithContentDescription("Go back").performClick()
        onNodeWithTag("moment-10-101").assertExists()
        onNodeWithContentDescription("Chat").performClick()
        assertEquals("chat",actions.last())
    }
    @Test fun landscapeAndLargeTextKeepEssentialActionsReachable()=runSkikoComposeUiTest(size=Size(1280f,640f),density=Density(2f,1.8f)) {
        var state by mutableStateOf(ExploreState(active=true,section="faves",faves=ExploreFeed(loaded=true,fresh=true,emptyReason="no_faves")))
        setContent {SriSuTheme(darkTheme=true) {ExploreContent(state,{state=state.copy(section=it)},{},{},{},{},{},{_,_->},{},{},{},{},{null},onBack={},onTab={})}}
        onNodeWithText("Faves").assertIsDisplayed()
        onNodeWithTag("explore-list").performScrollToNode(hasText("Find couples"))
        onNodeWithText("Find couples").performScrollTo().assertIsDisplayed().performClick()
        assertEquals("global",state.section)
    }
}
