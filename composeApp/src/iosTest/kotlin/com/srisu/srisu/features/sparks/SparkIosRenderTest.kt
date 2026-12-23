package com.srisu.srisu.features.sparks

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
import androidx.compose.runtime.mutableStateOf
import com.srisu.srisu.features.sparks.presentation.SparkContent
import com.srisu.srisu.features.sparks.presentation.SparkState
import kotlin.test.assertEquals

/** iOS simulator Compose runtime, synthetic data; does not exercise native picker/camera. */
@OptIn(ExperimentalTestApi::class)
class SparkIosRenderTest {
    private fun render(name:String,dark:Boolean=false,fontScale:Float=1f,small:Boolean=false) {
        val width=if(small) 320 else 390;val height=if(small) 568 else 844
        runSkikoComposeUiTest(size=Size(width*2f,height*2f),density=Density(2f,fontScale)) {
            mainClock.autoAdvance=false
            setContent {Box(Modifier.size(width.dp,height.dp).testTag("moment-screen")) {SriSuTheme(darkTheme=dark) {Surface {SparkRenderFixture(name)}}}}
            mainClock.advanceTimeBy(500);waitForIdle()
            mainClock.advanceTimeBy(500);waitForIdle()
            if (name == "keys") {
                onNodeWithText("Both answers are submitted").assertIsDisplayed()
                onNodeWithText("Answers unavailable on this device").assertIsDisplayed()
                onNodeWithText("Both answers are open").assertDoesNotExist()
            }
            val bitmap=onNodeWithTag("moment-screen").captureToImage().asSkiaBitmap()
            val png=Image.makeFromBitmap(bitmap).encodeToData(EncodedImageFormat.PNG)!!.bytes
            writePng(name+if(dark) "-dark" else "",png)
        }
    }
    @OptIn(ExperimentalForeignApi::class,BetaInteropApi::class)
    private fun writePng(name:String,bytes:ByteArray) {
        val directory=NSTemporaryDirectory()+"sparks"
        NSFileManager.defaultManager.createDirectoryAtPath(directory,true,null,null)
        val path="$directory/ios-$name.png"
        bytes.usePinned {NSData.create(bytes=it.addressOf(0),length=bytes.size.toULong()).writeToFile(path,true)}
        println("SPARK_RENDER $path")
    }
    @Test fun recoveryUnlock()=render("recovery-unlock")
    @Test fun recoveryReady()=render("recovery-ready")
    @Test fun recoveryErrorLargeText()=render("recovery-error-small",fontScale=1.6f,small=true)
    @Test fun unpaired()=render("unpaired")
    @Test fun historyEmpty()=render("history-empty")
    @Test fun search()=render("search")
    @Test fun topic()=render("topic")
    @Test fun quietDay()=render("quiet")
    @Test fun smallestTwoHundredPercent()=render("catalogue-active-small-200",fontScale=2f,small=true)
    @Test fun partnerAnsweredLargeText()=render("partner-small",fontScale=2f,small=true)
    @Test fun smallDefault()=render("decks-small",small=true)
    @Test fun smallPhoneReplyAndSkipConfirmation() {
        val session = SparkFixtures.session
        val state = mutableStateOf(SparkState(home = SparkFixtures.home, session = session,
            account = 1, loading = false, fresh = true, secure = true))
        var skipped = 0
        runSkikoComposeUiTest(size = Size(640f, 1136f), density = Density(2f, 1.5f)) {
            setContent {
                SriSuTheme(darkTheme = false) {
                    SparkContent(state.value, {}, {}, {}, {},
                        { state.value = state.value.copy(draft = state.value.draft.copy(text = it)) },
                        {}, { skipped++ }, {}, {}, {}, {})
                }
            }
            onNodeWithTag("question-primary").assertIsNotEnabled()
            val field = onNodeWithTag("question-answer")
            field.performScrollTo().performTextInput("A quiet walk")
            field.assertTextContains("A quiet walk")
            onNodeWithTag("question-primary").assertIsEnabled()
            onNodeWithText("Skip this Duet").performScrollTo().performClick()
            onNodeWithText("Skip for both of you?").assertIsDisplayed()
            assertEquals(0, skipped)
        }
    }
    @Test fun lovebirds()=render("lovebirds")
    @Test fun lovebirdsDark()=render("lovebirds-small",dark=true,small=true)
    @Test fun decks()=render("decks")
    @Test fun answer()=render("answer")
    @Test fun waiting()=render("waiting")
    @Test fun reveal()=render("reveal")
    @Test fun missingKeys()=render("keys")
    @Test fun darkAnswer()=render("answer",dark=true)
    @Test fun darkSmallLarge()=render("catalogue-active-small-200",dark=true,fontScale=2f,small=true)
    @Test fun dark()=render("decks-dark",dark=true)
    @Test fun smallLargeText()=render("answer-small-large-text",fontScale=1.6f,small=true)
}
