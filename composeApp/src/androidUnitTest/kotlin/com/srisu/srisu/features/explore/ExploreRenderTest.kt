package com.srisu.srisu.features.explore

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.*
import com.srisu.srisu.features.explore.presentation.*
import com.srisu.srisu.features.moments.MomentFixtures
import com.srisu.srisu.features.moments.presentation.HomeMomentsState
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.srisu.srisu.theme.SriSuTheme
import org.junit.Rule
import org.junit.Test
import org.junit.After
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.request.allowHardware
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="w390dp-h844dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(coil3.annotation.DelicateCoilApi::class)
class ExploreRenderTest {
    private var previousLoader: ImageLoader?=null
    private var renderLoader: ImageLoader?=null
    @After fun restoreLoader() {
        previousLoader?.let {SingletonImageLoader.setUnsafe(it)}
        renderLoader?.shutdown()
    }
    @get:Rule val compose=createAndroidComposeRule<androidx.activity.ComponentActivity>()
    @Test fun discoverMovesBetweenCouplesAndWithinThePhotoStrip() {
        compose.setContent {
            CompositionLocalProvider(androidx.compose.ui.platform.LocalInspectionMode provides true) {
                org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
            }
            SriSuTheme { com.srisu.srisu.features.moments.DiscoverSwipeFixture() }
        }
        compose.onNodeWithTag("selected-2").assertIsDisplayed()
        compose.onNodeWithTag("afterlight-pager").performTouchInput {
            down(center)
            moveBy(androidx.compose.ui.geometry.Offset(0f, -height * .12f), 100)
            cancel()
        }
        compose.onNodeWithTag("selected-2").assertIsDisplayed()
        compose.onNodeWithTag("afterlight-pager").performTouchInput { swipeLeft() }
        compose.onNodeWithTag("afterlight-thumb-1").assertIsSelected()
        compose.onNodeWithTag("afterlight-pager").performTouchInput { swipeUp() }
        compose.onNodeWithTag("selected-3").assertIsDisplayed()
        compose.onNodeWithText(com.srisu.srisu.features.moments.PublicMomentUiFixture.caption).assertIsDisplayed()
        compose.onNodeWithTag("afterlight-pager").performTouchInput { swipeUp() }
        compose.onNodeWithTag("selected-3").assertIsDisplayed()
        compose.onNodeWithText(com.srisu.srisu.features.moments.PublicMomentUiFixture.caption).performTouchInput {
            swipe(center, center + androidx.compose.ui.geometry.Offset(0f, height * 4f), 150)
        }
        compose.onNodeWithTag("selected-2").assertIsDisplayed()
    }

    private fun render(name:String,dark:Boolean=false,fontScale:Float=1f,small:Boolean=false) {
        previousLoader=SingletonImageLoader.get(compose.activity)
        renderLoader=ImageLoader.Builder(compose.activity).allowHardware(false).build()
        SingletonImageLoader.setUnsafe(renderLoader!!)
        if(small) RuntimeEnvironment.setQualifiers("w320dp-h640dp-xhdpi")
        compose.mainClock.autoAdvance=false
        compose.setContent {
            CompositionLocalProvider(androidx.compose.ui.platform.LocalInspectionMode provides true) {org.jetbrains.compose.resources.PreviewContextConfigurationEffect()}
            val density=LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density,fontScale)) {SriSuTheme(darkTheme=dark) {androidx.compose.material3.Surface {ExploreRenderFixture(name)}}}
        }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(500);compose.waitForIdle()
        val file=File("build/reports/explore/android-$name.png").apply {parentFile?.mkdirs()}
        compose.runOnIdle {
            val view=org.robolectric.shadows.ShadowDialog.getLatestDialog()?.takeIf {it.isShowing}?.window?.decorView ?: compose.activity.window.decorView
            val bitmap=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bitmap));file.outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)};bitmap.recycle()
        }
    }
    @Test fun momentsOnlyOfferRetryAfterAFailedOrMismatchedResponse() {
        var state by androidx.compose.runtime.mutableStateOf(HomeMomentsState())
        var active by androidx.compose.runtime.mutableStateOf(false)
        compose.setContent {
            SriSuTheme {
                YouTwoPane(state, 3, active, { state = HomeMomentsState(loading = true) }) { _, _ ->
                    androidx.compose.material3.Text("Gallery")
                }
            }
        }
        fun loading() {
            compose.onNodeWithContentDescription("Loading Moments").assertIsDisplayed()
            compose.onNodeWithText("Try again").assertDoesNotExist()
            compose.onNodeWithText("Gallery").assertDoesNotExist()
        }
        loading()
        compose.runOnIdle { active = true }
        loading()
        compose.runOnIdle { state = state.copy(loading = true) }
        loading()
        compose.runOnIdle { state = HomeMomentsState(home = MomentFixtures.home, fresh = true) }
        compose.onNodeWithText("Gallery").assertIsDisplayed()
        compose.runOnIdle { state = state.copy(loading = true) }
        compose.onNodeWithText("Gallery").assertIsDisplayed()
        compose.runOnIdle { state = state.copy(fresh = false, loading = false) }
        loading()
        compose.runOnIdle { state = state.copy(error = "Offline") }
        compose.onNodeWithText("Offline").assertIsDisplayed()
        compose.runOnIdle { active = false }
        loading()
        compose.runOnIdle { active = true; state = HomeMomentsState(home = MomentFixtures.home.copy(couple = null), fresh = true) }
        compose.onNodeWithText("Refresh to see your Moments.").assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()
        loading()
    }
    @Test fun together()=render("together")
    @Test fun togetherEmpty()=render("together-empty",dark=true,fontScale=1.6f,small=true)
    @Test fun visitor()=render("visitor")
    @Test fun visitorWithOneMoment()=render("visitor-single")
    @Test fun discoverWithOneMoment()=render("global-single")
    @Test fun visitorSmall()=render("visitor-small",dark=true,fontScale=1.6f,small=true)
    @Test fun momentsRootUsesThreeSectionsAndHidesBarWhileSearching() {
        render("global")
        compose.mainClock.autoAdvance=true
        compose.onNode(hasText("Moments") and isSelected()).assertIsDisplayed()
        compose.onNodeWithText("Discover").performClick()
        compose.onNodeWithText("You two").performClick()
        compose.onNodeWithContentDescription("Chat, 3 unread messages").assertHasClickAction()
        compose.onNodeWithText("Your shared Moments").assertIsDisplayed()
        compose.onNodeWithText("Discover").performClick()
        compose.onNodeWithContentDescription("Search couples or interests").performClick()
        compose.onNodeWithText("Hiking").performClick()
        compose.onNodeWithText("1 COUPLE").assertIsDisplayed()
        compose.onNodeWithText("Moments").assertDoesNotExist()
        compose.onNodeWithContentDescription("Clear search").performClick()
        compose.onNodeWithText("Explore couples").assertIsDisplayed()
        compose.onNodeWithContentDescription("Go back").performClick()
        compose.onNodeWithTag("moment-10-101").assertIsDisplayed().assertHasClickAction()
        compose.onNode(hasText("Moments") and isSelected()).assertIsDisplayed()
    }
    @Test fun global()=render("global")
    @Test fun faves()=render("faves")
    @Test fun empty()=render("faves-empty")
    @Test fun noActive()=render("no-active")
    @Test fun manage()=render("manage")
    @Test fun loading()=render("loading")
    @Test fun error()=render("error")
    @Test fun saving()=render("saving")
    @Test fun retry()=render("retry")
    @Test fun caughtUp()=render("caught-up")
    @Test fun dark()=render("faves-dark",dark=true)
    @Test fun largeText()=render("global-small-large-text",fontScale=1.6f,small=true)

    @Test fun savedMomentsAreIndividuallyAccessibleWithoutIntermediateSelection() {
        render("faves")
        compose.mainClock.autoAdvance=true
        compose.onNodeWithContentDescription("Moment 1 of 3 from Maya & Kiran: City day out").assertHasClickAction()
        compose.onNodeWithTag("explore-list").performScrollToNode(hasTestTag("moment-10-102"))
        compose.onNodeWithContentDescription("Moment 2 of 3 from Maya & Kiran: Worth the climb").assertHasClickAction()
        compose.onNodeWithTag("explore-list").performScrollToNode(hasTestTag("moment-10-103"))
        compose.onNodeWithContentDescription("Moment 3 of 3 from Maya & Kiran: Morning light").assertHasClickAction()
    }
    @Test fun discoveryPhotoPreviewsHaveAccessibleNames() {
        render("global");compose.mainClock.autoAdvance=true
        compose.onNodeWithContentDescription("Moment 1 of 3 from Maya & Kiran: City day out")
            .performScrollTo().assertHasClickAction().assertIsDisplayed()
    }

    @Test fun returningFromViewerRestartsTheGuardedImageLoad() {
        val calls=java.util.concurrent.atomic.AtomicInteger()
        val card=FakeExplore.card(10).copy(preview=FakeExplore.card(10).preview.copy(
            photos=listOf(com.srisu.srisu.features.moments.MomentFixtures.photo)))
        var state by androidx.compose.runtime.mutableStateOf(ExploreState(active=false,
            global=ExploreFeed(listOf(card),loaded=true,fresh=false)))
        compose.setContent {SriSuTheme {ExploreContent(state=state,onSelect={},onRefresh={},
            onMore={},onBroader={},onManage={},onLibrary={},onFave={_,_->},onRetryFave={},
            onMoment={},onProfile={},onPreferences={},loadImage={calls.incrementAndGet();null})}}
        compose.waitForIdle();org.junit.Assert.assertEquals(0,calls.get())
        compose.runOnIdle {state=state.copy(active=true,global=state.global.copy(fresh=true))}
        compose.waitForIdle()
        org.junit.Assert.assertTrue("Image requests after authorization: ${calls.get()}",calls.get()>0)
        val first=calls.get()
        compose.runOnIdle {state=state.copy(active=false,global=state.global.copy(fresh=false))}
        compose.waitForIdle()
        compose.runOnIdle {state=state.copy(active=true,global=state.global.copy(fresh=true))}
        compose.waitForIdle()
        org.junit.Assert.assertTrue("Image requests after returning: ${calls.get()} (before $first)",calls.get()>first)
    }
    @Test fun reauthorizationKeepsTheReadingPositionAndTabsKeepSeparateScroll() {
        var state by androidx.compose.runtime.mutableStateOf(ExploreState(active=true,
            global=ExploreFeed((1L..20).map {FakeExplore.card(it)},loaded=true,fresh=true),
            faves=ExploreFeed((30L..40).map {FakeExplore.card(it).copy(isFaved=true)},loaded=true,fresh=true)))
        lateinit var global: androidx.compose.foundation.lazy.LazyListState
        lateinit var saved: androidx.compose.foundation.lazy.LazyListState
        lateinit var scope: kotlinx.coroutines.CoroutineScope
        compose.setContent {
            global=androidx.compose.foundation.lazy.rememberLazyListState()
            saved=androidx.compose.foundation.lazy.rememberLazyListState()
            scope=androidx.compose.runtime.rememberCoroutineScope()
            SriSuTheme {ExploreContent(state,{state=state.copy(section=it)},{},{},{},{},{},{_,_->},{},{},{},{},{null},global,saved)}
        }
        compose.onNodeWithTag("explore-list").performScrollToIndex(12)
        compose.waitForIdle()
        compose.onNodeWithTag("moment-13-13").assertIsDisplayed()
        compose.runOnIdle {state=state.copy(active=false,global=state.global.copy(fresh=false))}
        compose.waitForIdle()
        compose.runOnIdle {state=state.copy(active=true,global=state.global.copy(fresh=true),section="faves")}
        compose.waitForIdle()
        compose.runOnIdle {scope.launch {saved.scrollToItem(3)}}
        compose.waitForIdle()
        val savedIndex=saved.firstVisibleItemIndex;val savedOffset=saved.firstVisibleItemScrollOffset
        compose.runOnIdle {state=state.copy(section="global")}
        compose.waitForIdle()
        compose.onNodeWithTag("moment-13-13").assertIsDisplayed()
        org.junit.Assert.assertEquals(savedIndex,saved.firstVisibleItemIndex)
        org.junit.Assert.assertEquals(savedOffset,saved.firstVisibleItemScrollOffset)
    }
}
