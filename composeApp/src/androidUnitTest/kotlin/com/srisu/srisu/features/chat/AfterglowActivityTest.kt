package com.srisu.srisu.features.chat

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.srisu.srisu.core.config.ApiEnvironment
import com.srisu.srisu.core.lifecycle.ApplicationLifetime
import com.srisu.srisu.features.challenges.FakeChallenges
import com.srisu.srisu.features.challenges.data.ChallengeReference
import com.srisu.srisu.features.challenges.presentation.ChallengeViewModel
import com.srisu.srisu.features.chat.matrix.MatrixChatMessage
import com.srisu.srisu.features.chat.matrix.presentation.ChatActivitySheet
import com.srisu.srisu.features.couplechat.data.ChatThemePreset
import com.srisu.srisu.features.couplechat.presentation.GlowMode
import com.srisu.srisu.features.moments.MomentFixtures
import com.srisu.srisu.features.plans.*
import com.srisu.srisu.features.plans.data.*
import com.srisu.srisu.features.plans.presentation.PlanViewModel
import com.srisu.srisu.features.sparks.*
import com.srisu.srisu.features.sparks.data.SparkReference
import com.srisu.srisu.features.sparks.presentation.SparkViewModel
import com.srisu.srisu.theme.SriSuChatTheme
import com.srisu.srisu.theme.SriSuTheme
import org.jetbrains.compose.resources.PreviewContextConfigurationEffect
import org.junit.*
import org.junit.runner.RunWith
import org.koin.compose.KoinIsolatedContext
import org.koin.dsl.koinApplication
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h740dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AfterglowActivityTest {
    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val lifetime = ApplicationLifetime()
    private val sessions = MomentFixtures.sessions()
    private val matrix = FakeSparkMatrix()
    private val room = SparkFixtures.session.roomId
    private val message = ChatFixtures.afterglow().messages.first()
    private val plans = FakePlans().apply { plan = plan.copy(roomId = room) }
    private val challenges = FakeChallenges().apply { session = session.copy(roomId = room) }
    private val sparks = FakeSparks()
    private val environment = ApiEnvironment("https://api.example.invalid/")
    private val device = FakePlanDevice()
    private var discussion: String? = null

    @After fun finish() { lifetime.close() }

    private fun show(card: MatrixChatMessage) {
        val bindings = module {
            viewModel { SparkViewModel(sparks, matrix, sessions) }
            viewModel { ChallengeViewModel(challenges, matrix, sessions, environment) }
            viewModel { PlanViewModel(plans, matrix, sessions, environment,
                PlanReminders(plans, sessions, environment, device, lifetime), device) }
        }
        val app = koinApplication { modules(bindings) }
        compose.setContent {
            DisposableEffect(app) { onDispose { app.close() } }
            CompositionLocalProvider(LocalInspectionMode provides true) { PreviewContextConfigurationEffect() }
            KoinIsolatedContext(context = app) {
                SriSuTheme {
                    SriSuChatTheme(ChatThemePreset.PURE) {
                        ChatActivitySheet(card, room, 1, "Sam", listOf(card), GlowMode.Auto, {}, { discussion = it }, {}, {})
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    @Test fun acceptDate() {
        show(message.copy(planReference = PlanReference(plans.plan.id, 3)))
        compose.onNodeWithText("I’m in").performScrollTo().performClick()
        compose.onNodeWithText("Both going").assertExists()
        assertEquals("accept", plans.requests.single().action)
    }

    @Test fun refuseDifferentCouple() {
        show(message.copy(planReference = PlanReference(plans.plan.id, 4)))
        compose.onNodeWithText("This activity is no longer available here.").assertExists()
        compose.onNodeWithText("I’m in").assertDoesNotExist()
    }

    @Test fun encryptedSparkAnswer() {
        show(message.copy(sparkReference = SparkReference(sparks.session.id, 3)))
        compose.onNode(hasSetTextAction()).performTextInput("An evening walk")
        compose.onNodeWithText("Answer").performScrollTo().performClick()
        compose.onNodeWithText("Waiting for Sam to answer.").assertExists()
        assertEquals(1, matrix.encryptions)
        assertEquals(SparkFixtures.envelope, sparks.received.single())
    }

    @Test fun joinChallengeThenAddSongWithoutConfirming() {
        challenges.session = challenges.session.copy(activity = challenges.session.activity.copy(id = "gestures-2-v1"))
        show(message.copy(challengeReference = ChallengeReference(challenges.session.id, 3)))
        compose.onNodeWithText("Join challenge").performScrollTo().performClick()
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("Bloom")
        compose.onAllNodes(hasSetTextAction())[1].performTextInput("Our bus ride")
        compose.onNodeWithText("Add to chat draft").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals("🎶 Bloom\nOur bus ride", discussion)
        assertEquals("accept", challenges.requests.single().action)
    }
}
