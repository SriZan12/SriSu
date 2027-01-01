package com.srisu.srisu.home

import android.graphics.Bitmap
import android.view.ViewGroup
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.compose.ui.graphics.toArgb
import com.srisu.srisu.theme.BetweenUs
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import com.srisu.srisu.features.home.HomeRenderFixture
import com.srisu.srisu.features.home.HomeRenderFixtures
import com.srisu.srisu.features.home.dashboard.screen.HomeActions
import com.srisu.srisu.features.home.dashboard.screen.HomeInteractions
import com.srisu.srisu.theme.SriSuTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeRenderTest {
    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val events = mutableListOf<String>()
    private val actions = HomeActions(onNotifications = { events += "notifications" }, onCoupleProfile = { events += "profile" },
        onViewMoments = { c, p -> events += "moments:$c:$p" }, onCreateMoment = { events += "create:$it" },
        onChat = { events += "chat" }, onAsk = { events += "ask" }, onPlanner = { events += "planner" },
        onChallenge = { events += "challenge:$it" }, onPlan = { events += "plan:$it" },
        onFindPartner = { events += "find" }, onInvitations = { events += "invitations" },
        onQuestion = { events += "question:$it" }, onDraft = { events += "draft:$it" }, onChatMessage = { events += "message:$it" })
    private fun render(name: String, scale: Float = 1f) {
        compose.setContent {
            CompositionLocalProvider(androidx.compose.ui.platform.LocalInspectionMode provides true) {
                org.jetbrains.compose.resources.PreviewContextConfigurationEffect()
            }
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, scale)) {
                SriSuTheme(darkTheme = false) { HomeRenderFixture(name, actions,
                    HomeInteractions(suggest = { events += "idea:$it" }, idea = { _, interested, withdraw -> events += "interest:$interested:$withdraw" }), { events += "retry" }) }
            }
        }
        compose.waitForIdle(); capture("$name-${scale}-${compose.activity.resources.configuration.screenWidthDp}-top")
    }
    private fun scroll(label: String): SemanticsNodeInteraction {
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(label))
        return compose.onNodeWithText(label)
    }
    private fun capture(name: String, verify: (Bitmap) -> Unit = {}) {
        compose.waitForIdle()
        val output = File("build/reports/home/$name.png").apply { parentFile?.mkdirs() }
        compose.runOnIdle {
            val view = compose.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            try {
                view.draw(android.graphics.Canvas(bitmap))
                output.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                verify(bitmap)
            } finally {
                bitmap.recycle()
            }
        }
    }
    @Test fun sparkHeroAndMomentsHaveIndependentDestinations() {
        render("spark")
        compose.onNodeWithText("You & Aatithi").assertIsDisplayed()
        scroll("Add Moment").performClick()
        scroll("Answer to reveal").performClick()
        compose.onNodeWithText("Day 248 together").performClick()
        assertEquals(listOf("create:10", "question:11111111-1111-4111-8111-111111111111", "profile"), events)
        scroll("Our story so far"); capture("spark-bottom")
    }
    @Test fun moonGardenSkyContinuesBehindStatusIcons() {
        render("spark")
        repeat(2) { compose.onNodeWithContentDescription("Next wallpaper").performClick() }
        compose.onNodeWithContentDescription("Moon garden").assertExists()
        val title = compose.onNodeWithText("You & Aatithi")
        val before = title.fetchSemanticsNode().boundsInRoot.top
        compose.runOnIdle {
            val content = compose.activity.findViewById<ViewGroup>(android.R.id.content)
            ViewCompat.dispatchApplyWindowInsets(content.getChildAt(0), WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 96, 0, 0)).build())
        }
        compose.waitForIdle()
        check(title.fetchSemanticsNode().boundsInRoot.top > before)
        capture("moon-garden") { bitmap ->
            assertEquals(BetweenUs.sky(2, dark = false).toArgb(), bitmap.getPixel(8, 8))
            assertEquals(bitmap.getPixel(8, 104), bitmap.getPixel(8, 8))
        }
    }

    @Test fun wallpaperTimerLeavesTheSelectedNoteAloneAndDragPauses() {
        render("message")
        compose.onNodeWithTag("home-notes").performTouchInput { swipeLeft() }
        compose.onNodeWithText("Moment").assertIsSelected()
        compose.mainClock.advanceTimeBy(9_000)
        compose.onNodeWithContentDescription("Alpine morning").assertExists()
        compose.onNodeWithText("Moment").assertIsSelected()
        compose.onNodeWithTag("home-wallpaper").performTouchInput { swipeLeft() }
        compose.onNodeWithContentDescription("Moon garden").assertExists()
        compose.mainClock.advanceTimeBy(10_000)
        compose.onNodeWithContentDescription("Moon garden").assertExists()
        compose.onNodeWithContentDescription("Play wallpapers").assertExists()
    }

    @Test fun birthdayWallpaperPausesManuallyAndKeepsQuestion() {
        render("birthday")
        compose.onNodeWithText("Aatithi’s birthday").assertIsDisplayed()
        compose.onNodeWithContentDescription("Party skies").assertExists()
        compose.onNodeWithContentDescription("Next wallpaper").performClick()
        compose.onNodeWithContentDescription("Alpine morning").assertExists()
        compose.onNodeWithContentDescription("Play wallpapers").performClick()
        compose.onNodeWithText("Answer to reveal").assertIsDisplayed()
        compose.onNodeWithText("Thinking of you").performClick()
        assertEquals(listOf("draft:birthday"), events)
    }
    @Test fun momentNoteOpensPartnerSequence() {
        render("spark")
        compose.onNodeWithText("Moment").performClick()
        compose.onNodeWithText("Open →").performClick()
        assertEquals(listOf("moments:10:2"), events)
    }
    @Test fun homeBellOpensTheNotificationCentre() {
        render("spark")
        compose.onNodeWithContentDescription("Notifications").performClick()
        assertEquals(listOf("notifications"), events)
    }
    @Test fun latestMessageOpensItsMessageAndAskIsSeparate() {
        render("message")
        scroll("Message").performClick()
        scroll("found the trail we talked about…").performClick()
        scroll("Ask").performClick()
        assertEquals(listOf("message:message", "ask"), events)
    }
    @Test fun quietChipsAreDraftsAndIdeasAreSeparateMutations() {
        render("quiet")
        scroll("Message").performClick()
        scroll("👋 Thinking of you").performClick()
        scroll("☕ Coffee").performClick()
        assertEquals(listOf("draft:thinking", "idea:coffee"), events)
        capture("quiet-bottom")
    }
    @Test fun unpairedHasNoFictionalQuestionOrStatistics() {
        render("unpaired")
        scroll("Find your partner").performClick()
        compose.onNodeWithText("Our story so far").assertDoesNotExist()
        compose.onNodeWithText("Answer to reveal").assertDoesNotExist()
        assertEquals(listOf("find"), events)
    }
    @Test fun sentInvitationOpensExistingReview() {
        render("sent"); scroll("Review invitation").performClick()
        assertEquals(listOf("invitations"), events)
    }
    @Test fun receivedInvitation() = render("received")
    @Test fun newlyConnected() = render("new")
    @Test fun loadingNeverClaimsCaughtUp() {
        render("loading"); compose.onNodeWithText("You’re all caught up").assertDoesNotExist()
    }
    @Test fun failureRetriesInsteadOfOfferingToReconnect() {
        render("failed"); compose.onNodeWithText("Try again").performClick()
        compose.onNodeWithText("Find your partner").assertDoesNotExist(); assertEquals(listOf("retry"), events)
    }
    @Test fun failedSectionsNeverClaimEmpty() {
        render("sections-failed"); compose.onNodeWithText("Your question couldn’t refresh.").assertExists()
        compose.onNodeWithText("Nothing planned yet").assertDoesNotExist()
    }
    @Test @Config(qualifiers = "w320dp-h700dp-xhdpi") fun compactHome() {
        render("spark"); scroll("Answer to reveal").assertIsDisplayed()
        capture("compact-question"); scroll("Our story so far"); capture("compact-bottom")
    }
    @Test @Config(qualifiers = "w430dp-h932dp-xhdpi") fun widerPhone() = render("message")
    @Test @Config(qualifiers = "w320dp-h700dp-xhdpi") fun portraitsStayAlignedWithWrappedLabels() {
        render("quiet", 2f)
        fun top(label: String) = compose.onNode(SemanticsMatcher(label) {
            it.config.getOrNull(SemanticsActions.OnClick)?.label == label
        }).fetchSemanticsNode().boundsInRoot.top
        assertEquals(top("Set your private status"), top("Chat with your partner"), 1f)
    }
    @Test @Config(qualifiers = "w320dp-h700dp-xhdpi") fun longContentRemainsReadableAndActionsReachable() {
        render("long-content")
        compose.onNodeWithText("You & ${HomeRenderFixtures.longName}").performClick()
        scroll("Go first").assertIsDisplayed(); capture("long-question")
        scroll("Plans").assertIsDisplayed()
        assertEquals(listOf("profile"), events)
    }
    @Test @Config(qualifiers = "w320dp-h700dp-xhdpi") fun incomingPlanAtLargeTextKeepsBothResponses() {
        render("incoming-plan", 2f)
        scroll("I’m in").assertIsDisplayed()
        scroll("Another day").assertIsDisplayed(); capture("incoming-large")
    }
    @Test fun waitingPlanKeepsItsChatNudge() {
        render("waiting-plan")
        scroll("👋 Nudge in chat").performClick(); capture("waiting-plan")
        assertEquals(listOf("draft:nudge"), events)
    }
    @Test fun staleQuestionKeepsRetryAndAnswerSeparate() {
        render("stale-question")
        scroll("Question hasn’t refreshed. Open it to check the latest state.").assertIsDisplayed()
        compose.onNodeWithText("Answer to reveal").assertExists(); capture("stale-question")
    }
    @Test fun allPlansOpensAgendaDirectly() {
        render("spark")
        compose.onNodeWithText("Shared ideas").assertDoesNotExist()
        scroll("All plans →").performClick()
        compose.onNodeWithText("Plans & ideas").assertDoesNotExist()
        assertEquals(listOf("plan:null"), events)
    }
    @Test fun partnerIdeaKeepsItsInterestAction() {
        render("partner-idea")
        scroll("An idea for later").assertIsDisplayed()
        compose.onNodeWithText("Nothing planned yet").assertDoesNotExist()
        scroll("Me too").performClick(); capture("partner-idea")
        assertEquals(listOf("interest:true:false"), events)
    }
    @Test @Config(qualifiers = "w320dp-h700dp-xhdpi") fun compactAtTwoHundredPercent() {
        render("quiet", 2f)
        scroll("Go first").assertIsDisplayed(); capture("large-question")
        scroll("Plan a date").assertIsDisplayed(); capture("large-actions")
        scroll("Plans").assertIsDisplayed(); capture("large-bottom")
    }
}
