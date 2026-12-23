package com.srisu.srisu.features.profile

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
import com.srisu.srisu.features.home.profile.presentation.screen.ProfileInitialization
import kotlinx.cinterop.*
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import platform.Foundation.*
import kotlin.test.Test

/** iOS simulator Compose runtime, synthetic data; does not exercise native picker/camera. */
@OptIn(ExperimentalTestApi::class)
class ProfileIosRenderTest {
    @Test fun signOutOnlyAppearsForRecoveryOrAtFormBottom() = runSkikoComposeUiTest(size=Size(640f,1280f),density=Density(2f)) {
        val error = androidx.compose.runtime.mutableStateOf<String?>(null)
        val ready = androidx.compose.runtime.mutableStateOf(false)
        setContent { SriSuTheme {
            if (ready.value) ProfileRenderFixture()
            else ProfileInitialization(error.value, { error.value = null }, {})
        } }
        onNodeWithContentDescription("Loading profile").assertIsDisplayed()
        onNodeWithText("Sign out").assertDoesNotExist()
        runOnIdle { error.value = "Offline" }
        onNodeWithText("Sign out").assertIsDisplayed()
        onNodeWithText("Retry").performClick()
        onNodeWithText("Sign out").assertDoesNotExist()
        runOnIdle { ready.value = true }
        onNodeWithText("Sign out").assertIsNotDisplayed()
        onNodeWithText("Sign out").performScrollTo().assertIsDisplayed()
    }
    private fun render(name:String,dark:Boolean=false,fontScale:Float=1f,small:Boolean=false) {
        val width=if(small) 320 else 390;val height=if(small) 640 else 844
        runSkikoComposeUiTest(size=Size(width*2f,height*2f),density=Density(2f,fontScale)) {
            mainClock.autoAdvance=false
            setContent {Box(Modifier.size(width.dp,height.dp).testTag("moment-screen")) {SriSuTheme(darkTheme=dark) {Surface {ProfileRenderFixture()}}}}
            mainClock.advanceTimeBy(500);waitForIdle()
            mainClock.advanceTimeBy(500);waitForIdle()
            val bitmap=onNodeWithTag("moment-screen").captureToImage().asSkiaBitmap()
            val png=Image.makeFromBitmap(bitmap).encodeToData(EncodedImageFormat.PNG)!!.bytes
            writePng(name,png)
        }
    }
    @OptIn(ExperimentalForeignApi::class,BetaInteropApi::class)
    private fun writePng(name:String,bytes:ByteArray) {
        val directory=NSTemporaryDirectory()+"profile"
        NSFileManager.defaultManager.createDirectoryAtPath(directory,true,null,null)
        val path="$directory/ios-$name.png"
        bytes.usePinned {NSData.create(bytes=it.addressOf(0),length=bytes.size.toULong()).writeToFile(path,true)}
        println("PROFILE_RENDER $path")
    }
    @Test fun standard()=render("standard")
    @Test fun small()=render("small",small=true)
    @Test fun largeText()=render("large-text",fontScale=1.6f,small=true)
    @Test fun nextAndDoneMoveFocusAndSaveRemainsReachable()=runSkikoComposeUiTest(size=Size(640f,1280f),density=Density(2f,1.6f)) {
        setContent {SriSuTheme {ProfileRenderFixture()}}
        onNodeWithTag("profile-name").performScrollTo().performClick().performImeAction()
        onNodeWithTag("profile-username").assertIsFocused().performImeAction()
        onNodeWithTag("profile-bio").assertIsFocused().performImeAction()
        onNodeWithTag("profile-bio").assertIsNotFocused()
        onNodeWithText("Update Profile").performScrollTo().assertIsDisplayed()
    }
}
