package com.srisu.srisu.features.explore

import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.srisu.srisu.features.explore.data.*
import com.srisu.srisu.features.explore.presentation.*
import com.srisu.srisu.features.moments.data.*
import com.srisu.srisu.theme.SriSuTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import srisu.composeapp.generated.resources.Res
import java.io.File

/** Real Android input/IME and scrolling, synthetic accounts. Never touches the user's session. */
class ExploreDeviceTest {
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
    private val actions=mutableListOf<String>()
    private val cards=(1L..30L).map {id->
        val previews=(1L..3L).map {n->MomentPreview(id*100+n,if(n==1L) "City day out" else "A little time together",
            photos=listOf(MomentPhoto(id*100+n,"fixture",width=900,height=1200)),expiresAt="2026-11-26T12:00:00Z")}
        ExploreCard(ExploreCouple(id,"Maya & Kiran $id",listOf("one","two"),sharedInterests=listOf("Hiking")),previews.first(),previews=previews,activeCount=if(id==1L) 4 else 3,hasUnopened=true)
    }
    private var state by mutableStateOf(ExploreState(active=true,global=ExploreFeed(cards,loaded=true,fresh=true),
        faves=ExploreFeed(cards.take(2).map {it.copy(isFaved=true)},loaded=true,fresh=true),
        interests=listOf(ExploreInterest(1,"Hiking","outdoors"),ExploreInterest(2,"Sunrises","outdoors")),
        library=SavedLibrary(listOf(SavedCouple(1,cards.first().couple,true,true)),loaded=true),savedTotal=1))
    @OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)
    private fun show(scale:Float=1f,dark:Boolean=false,width:Int?=null) {
        compose.activityRule.scenario.onActivity {it.enableEdgeToEdge()}
        compose.setContent {
            val density=LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density,scale)) {
                SriSuTheme(darkTheme=dark) {
                    Box(if(width!=null) Modifier.width(width.dp).fillMaxHeight() else Modifier.fillMaxSize()) {
                        ExploreContent(state,onSelect={state=state.copy(section=it)},onRefresh={actions+="refresh"},onMore={},onBroader={},
                            onManage={state=state.copy(managing=it)},onLibrary={},onFave={id,value->actions+="fave:$id:$value";state=state.copy(preferences=state.preferences+(id to FaveStatus(value)))},
                            onRetryFave={},onMoment={actions+="sequence:$it"},onProfile={actions+="profile:$it"},onPreferences={},loadImage={Res.readBytes("drawable/will.jpg")},
                            onBack={actions+="back"},onQuery={state=state.copy(query=it)},onInterest={state=state.copy(interestId=it)},
                            partnerName="Kanchu",onShare={c,id->actions+="share:$c:$id"},onOpenMoment={id,moment->actions+="moment:$id:$moment"},onChat={actions+="chat"},onCreate={actions+="create"},onTab={})
                    }
                }
            }
        }
        compose.waitForIdle()
    }
    private fun capture(name:String) {
        compose.waitForIdle()
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        instrumentation.waitForIdleSync()
        val bitmap=instrumentation.uiAutomation.takeScreenshot()
        File(instrumentation.targetContext.filesDir,"explore-$name.png").outputStream().use {bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}
        bitmap.recycle()
    }
    @Test fun chatBadgeUpdatesAndClearsWithoutChangingTheAction() {
        var count by mutableStateOf<Int?>(3)
        compose.setContent { SriSuTheme { MomentsChatButton(count) { actions += "chat" } } }
        compose.onNodeWithContentDescription("Chat, 3 unread messages").assertIsDisplayed()
        compose.runOnIdle { count = 100 }
        compose.onNodeWithContentDescription("Chat, more than 99 unread messages").assertIsDisplayed()
        compose.runOnIdle { count = 1 }
        compose.onNodeWithContentDescription("Chat, 1 unread message").assertIsDisplayed()
        compose.runOnIdle { count = 0 }
        compose.onNodeWithContentDescription("Chat").performClick()
        assertEquals(listOf("chat"), actions)
    }
    @Test fun searchKeyboardSelectedMomentAndBack() {
        show();capture("discover")
        compose.onNodeWithTag("moment-1-101").performClick()
        compose.onNodeWithTag("private-fave-1").performClick()
        compose.onNodeWithText("4").assertIsDisplayed()
        assertEquals(listOf("moment:1:101", "fave:1:true"), actions)
        compose.onNodeWithContentDescription("Search couples or interests").performClick()
        compose.onNodeWithTag("explore-search").assertIsFocused().performTextInput("Hiking")
        compose.onNodeWithTag("explore-search").assertTextContains("Hiking");capture("keyboard")
        compose.onNodeWithTag("explore-search").performImeAction()
        capture("results")
        compose.onNodeWithContentDescription("Go back").performClick()
        compose.onNodeWithText("Faves").performClick();capture("faves")
        compose.onNodeWithTag("explore-list").performScrollToNode(hasTestTag("moment-1-102"))
        compose.onNodeWithTag("moment-1-102").performScrollTo().performClick()
        compose.onNodeWithTag("explore-list").performScrollToIndex(0)
        assertEquals("moment:1:102", actions.last())
        compose.onNodeWithText("+1").performClick()
        assertEquals("sequence:1", actions.last())
        compose.onNodeWithContentDescription("Your Faves and followers").performClick()
        compose.onNodeWithText("Your Faves · 1").assertIsDisplayed();capture("library")
        compose.onNodeWithContentDescription("Go back").performClick()
        compose.onNodeWithContentDescription("Chat").performClick()
        compose.onNodeWithContentDescription("New Moment").performClick()
        assertTrue(actions.containsAll(listOf("chat","create")))
    }
    @Test fun privateSaveOffersUndoWithoutOpeningTheViewer() {
        show()
        compose.onNodeWithTag("private-fave-1").performClick()
        compose.onNodeWithText("Saved to private Faves").assertIsDisplayed()
        compose.onNodeWithText("Undo").performClick()
        assertEquals(listOf("fave:1:true", "fave:1:false"), actions)
    }
    @Test fun galleryAndJournalTargetTheSelectedMoment() {
        show()
        compose.onNodeWithTag("moment-2-201").performClick()
        compose.onNodeWithText("Faves").performClick()
        compose.onAllNodesWithText("Show Kanchu").onFirst().performScrollTo().performClick()
        compose.onAllNodesWithText("Appreciate").onFirst().performClick()
        assertEquals(listOf("moment:2:201","share:1:101","moment:1:101"),actions)
    }
    @Test fun scrollAndManualRefresh() {
        show()
        compose.onNodeWithTag("explore-list").performScrollToIndex(29)
        compose.onNodeWithTag("moment-30-3001").assertIsDisplayed()
        compose.waitForIdle()
        compose.onNodeWithText("Maya & Kiran 30").performClick();assertTrue(actions.contains("profile:30"))
        compose.onNodeWithTag("explore-list").performScrollToIndex(0)
        assertFalse(actions.contains("refresh"))
        compose.onNodeWithTag("explore-pull-refresh").performTouchInput {swipeDown(startY=height*.15f,endY=height*.85f,durationMillis=650)}
        compose.waitUntil(5000) {actions.contains("refresh")}
    }
    @Test fun darkSmallLargeTextEmpty() {
        show(scale=1.8f,dark=true,width=320);capture("dark-small-large")
        compose.onNodeWithText("Faves").performClick()
        compose.runOnIdle {state=state.copy(faves=ExploreFeed(loaded=true,fresh=true,emptyReason="no_faves"))}
        compose.onNodeWithText("Keep your favourites close").assertIsDisplayed()
        compose.onNodeWithTag("explore-list").performScrollToNode(hasText("Find couples"))
        compose.onNodeWithText("Find couples").performClick();capture("dark-discover")
        assertEquals("global",state.section)
    }

    @Test fun gestureScrollCollectsDebugFrameTimings() {
        show()
        val timings=java.util.Collections.synchronizedList(mutableListOf<Long>())
        val cpuTimes=java.util.Collections.synchronizedList(mutableListOf<Long>())
        val late=java.util.concurrent.atomic.AtomicInteger()
        val thread=android.os.HandlerThread("explore-frame-qa").apply {start()}
        val listener=android.view.Window.OnFrameMetricsAvailableListener {_,metrics,_->
            val elapsed=metrics.getMetric(android.view.FrameMetrics.TOTAL_DURATION)
            timings+=elapsed
            cpuTimes+=metrics.getMetric(android.view.FrameMetrics.LAYOUT_MEASURE_DURATION) +
                metrics.getMetric(android.view.FrameMetrics.DRAW_DURATION) +
                metrics.getMetric(android.view.FrameMetrics.ANIMATION_DURATION)
            if (android.os.Build.VERSION.SDK_INT >= 31 && elapsed > metrics.getMetric(android.view.FrameMetrics.DEADLINE)) {
                late.incrementAndGet()
            }
        }
        compose.activityRule.scenario.onActivity {it.window.addOnFrameMetricsAvailableListener(listener,android.os.Handler(thread.looper))}
        try {
            repeat(4) {compose.onNodeWithTag("explore-list").performTouchInput {swipeUp(durationMillis=450)}}
            repeat(4) {compose.onNodeWithTag("explore-list").performTouchInput {swipeDown(durationMillis=450)}}
            compose.waitForIdle()
        } finally {
            compose.activityRule.scenario.onActivity {it.window.removeOnFrameMetricsAvailableListener(listener)}
            thread.quitSafely();thread.join(3000)
        }
        val values=synchronized(timings) {timings.sorted()}
        assertTrue("Real Android window frames must be sampled",values.isNotEmpty())
        fun percentile(p:Double)=values[((values.size-1)*p).toInt()]/1_000_000.0
        val cpu=synchronized(cpuTimes) {cpuTimes.sorted()}
        val report=org.json.JSONObject().put("scope","Android debug build with synthetic local images")
            .put("frames",values.size).put("p50_ms",percentile(.5)).put("p95_ms",percentile(.95))
            .put("layout_draw_animation_p95_ms",cpu[((cpu.size-1)*.95).toInt()]/1_000_000.0)
            .put("missed_deadline",if(android.os.Build.VERSION.SDK_INT >= 31) late.get() else org.json.JSONObject.NULL)
            .put("max_ms",values.last()/1_000_000.0).put("over_16_67_ms",values.count {it>16_670_000})
        File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir,"explore-scroll-frames.json").writeText(report.toString(2))
    }
}
