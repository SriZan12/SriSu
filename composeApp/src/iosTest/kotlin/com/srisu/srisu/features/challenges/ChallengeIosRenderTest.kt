package com.srisu.srisu.features.challenges

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.srisu.srisu.theme.SriSuTheme
import kotlinx.cinterop.*
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import platform.Foundation.*
import kotlin.test.Test
import com.srisu.srisu.features.challenges.presentation.*

/** iOS simulator Compose runtime, synthetic data; does not exercise native picker/camera. */
@OptIn(ExperimentalTestApi::class)
class ChallengeIosRenderTest {
    private fun render(name:String,dark:Boolean=false,fontScale:Float=1f,small:Boolean=false) {
        val width=if(small) 320 else 390;val height=if(small) 640 else 844
        runSkikoComposeUiTest(size=Size(width*2f,height*2f),density=Density(2f,fontScale)) {
            mainClock.autoAdvance=false
            setContent {Box(Modifier.size(width.dp,height.dp).testTag("moment-screen")) {SriSuTheme(darkTheme=dark) {Surface {ChallengeRenderFixture(name)}}}}
            mainClock.advanceTimeBy(500);waitForIdle()
            mainClock.advanceTimeBy(500);waitForIdle()
            if (name == "drawing") {
                onNodeWithText("Draw an idea").performClick()
                mainClock.advanceTimeBy(256)
                waitForIdle()
            }
            val bitmap=onNodeWithTag("moment-screen").captureToImage().asSkiaBitmap()
            val png=Image.makeFromBitmap(bitmap).encodeToData(EncodedImageFormat.PNG)!!.bytes
            writePng(name,png)
        }
    }
    @OptIn(ExperimentalForeignApi::class,BetaInteropApi::class)
    private fun writePng(name:String,bytes:ByteArray) {
        val directory=NSTemporaryDirectory()+"challenges"
        NSFileManager.defaultManager.createDirectoryAtPath(directory,true,null,null)
        val path="$directory/ios-$name.png"
        bytes.usePinned {NSData.create(bytes=it.addressOf(0),length=bytes.size.toULong()).writeToFile(path,true)}
        println("CHALLENGE_RENDER $path")
    }
    @Test fun drawThenInviteAndOpenTrail() {
        runSkikoComposeUiTest(size = Size(780f, 1688f), density = Density(2f)) {
            val state = androidx.compose.runtime.mutableStateOf(ChallengeState(home = ChallengeFixtures.home,
                account = 1, loading = false, fresh = true))
            var invited = false
            setContent {
                SriSuTheme {
                    ChallengeContent(state.value, { state.value = state.value.copy(selected = null) }, {}, {}, {},
                        { state.value = state.value.copy(selected = it) }, {},
                        { apart, quick -> state.value = state.value.copy(apart = apart, quick = quick) },
                        { state.value = state.value.copy(historyTab = it, selected = null) },
                        {}, { invited = true }, {}, {}, {})
                }
            }
            onNodeWithText("Works apart").performClick()
            onNodeWithText("Draw an idea").performScrollTo().performClick()
            mainClock.advanceTimeBy(850)
            waitForIdle()
            val first = kotlin.test.assertNotNull(state.value.selected)
            kotlin.test.assertNotEquals("together", first.mode)
            onNodeWithText("Draw again").performScrollTo().performClick()
            waitForIdle()
            kotlin.test.assertNotEquals(first.id, state.value.selected?.id)
            onNodeWithText("Invite Sam").performScrollTo().performClick()
            waitForIdle()
            kotlin.test.assertTrue(invited)
            onNodeWithContentDescription("Our trail").performClick()
            onNodeWithText("See the idea").performScrollTo().assertIsDisplayed()
        }
    }

    @Test fun partnerTrackOpensTheLinkedMessageWithoutChangingProgress() {
        runSkikoComposeUiTest(size = Size(640f, 1280f), density = Density(2f, 1.3f)) {
            var target: String? = null
            val activity = ChallengeFixtures.collections.first().activities[1]
            val active = ChallengeFixtures.session.copy(activity = activity, state = "active")
            setContent {
                SriSuTheme(darkTheme = true) {
                    ChallengeContent(ChallengeState(home = ChallengeFixtures.home, session = active,
                        account = 1, loading = false, fresh = true), {}, {}, {}, {}, {}, {}, { _, _ -> },
                        {}, {}, {}, { error("Unexpected confirmation") }, {}, {},
                        songs = ChallengeSongs(partner = "Shared track", partnerEvent = "demo-event"),
                        songChat = { target = it })
                }
            }
            onNodeWithText("Shared track").performScrollTo().performClick()
            waitForIdle()
            kotlin.test.assertEquals("demo-event", target)
        }
    }

    @Test fun exportDrawing() = kotlinx.coroutines.test.runTest {
        val portrait = listOf(PenLine(0, listOf(androidx.compose.ui.geometry.Offset(5f, 4f)))).portraitMedia()
        kotlin.test.assertEquals(930, portrait.width)
        kotlin.test.assertTrue(portrait.bytes.take(4) == listOf<Byte>(-119, 80, 78, 71))
    }
    @Test fun song()=render("song")
    @Test fun songDark()=render("song-dark",dark=true,small=true)
    @Test fun portrait()=render("portrait")
    @Test fun unpaired()=render("unpaired")
    @Test fun midDraw()=render("drawing")
    @Test fun catalogue()=render("catalogue")
    @Test fun invitation()=render("invited")
    @Test fun detail()=render("detail")
    @Test fun active()=render("active")
    @Test fun paused()=render("paused")
    @Test fun completed()=render("completed")
    @Test fun failed()=render("failed")
    @Test fun history()=render("history")
    @Test fun dark()=render("catalogue-dark",dark=true)
    @Test fun smallLargeText()=render("invited-small-large-text",fontScale=1.6f,small=true)
}
