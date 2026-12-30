package com.srisu.srisu.features.challenges

import androidx.activity.ComponentActivity
import androidx.test.platform.app.InstrumentationRegistry
import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.srisu.srisu.features.challenges.data.*
import com.srisu.srisu.features.challenges.presentation.*
import com.srisu.srisu.theme.SriSuTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Synthetic partners with the production layout, system keyboard, gestures and image encoder. */
class ChallengesDeviceTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var sent: String? = null
    private var image: ByteArray? = null
    private var chat = false
    private var action: String? = null

    private fun show(id: String) {
        val idea = ChallengeActivity(id, "play", "Together", "Your turn", 10, "either", "free",
            listOf("Try a little activity."), "You can also talk.")
        val session = ChallengeSession("demo", 3, 2, idea, "active", 2, acceptedBy = listOf(1,2),
            createdAt = "2026-01-01", roomId = "demo")
        val home = ChallengeHome(couple = 3, members = listOf(ChallengeMember(1, "Alex"), ChallengeMember(2, "Sam")))
        compose.setContent {
            SriSuTheme {
                ChallengeContent(ChallengeState(home, session, account = 1, loading = false, fresh = true),
                    {}, { chat = true }, {}, {}, {}, {}, {_,_->}, {}, {}, {}, { action = it }, {}, {},
                    share = { _, song, drawing ->
                        sent = song
                        if (drawing.isNotEmpty()) image = drawing.portraitMedia().bytes
                    })
            }
        }
    }

    @Test fun songOpensChatWithExplicitSendAndDoesNotConfirm() {
        show(SONG_SWAP)
        compose.onNodeWithText("Add my song").performScrollTo().performClick()
        val fields = compose.onAllNodes(hasSetTextAction())
        fields[0].performClick().performTextInput("First light")
        fields[1].performClick().performTextInput("For the morning.")
        compose.waitUntil(8_000) {
            val ui = InstrumentationRegistry.getInstrumentation().uiAutomation
            ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand("dumpsys input_method"))
                .bufferedReader().use { it.readText().contains("mInputShown=true") }
        }
        compose.onNodeWithText("Send in chat").performScrollTo().assertIsDisplayed().performClick()
        compose.waitUntil(5000) { chat }
        assertEquals("🎶 First light\nFor the morning.", sent)
        assertNull(action)
    }

    @Test fun portraitTouchUndoAndSend() {
        show(PORTRAITS)
        compose.onNodeWithText("Draw Sam").performScrollTo().performClick()
        val paper = compose.onNodeWithContentDescription("Draw on the paper with your finger")
        paper.performTouchInput { swipe(centerLeft, centerRight, 300) }
        compose.onNodeWithContentDescription("Undo stroke").performClick()
        compose.onNodeWithText("Send in chat").assertIsNotEnabled()
        paper.performTouchInput { swipe(center, bottomCenter, 300) }
        compose.onNodeWithText("Send in chat").performScrollTo().performClick()
        compose.waitUntil(10000) { chat }
        assertArrayEquals(byteArrayOf(-119, 80, 78, 71), image?.take(4)?.toByteArray())
        assertNull(action)
    }
}
