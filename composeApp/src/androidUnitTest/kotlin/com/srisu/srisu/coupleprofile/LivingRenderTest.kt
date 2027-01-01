package com.srisu.srisu.coupleprofile

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.srisu.srisu.features.coupleprofile.data.*
import com.srisu.srisu.features.coupleprofile.presentation.*
import com.srisu.srisu.navigation.graph.ChatNav
import com.srisu.srisu.navigation.graph.Route
import com.srisu.srisu.theme.SriSuTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="w360dp-h740dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LivingRenderTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val me = LivingProfile(1,0,"","Asha","asha",me=PersonalSide())

    @Test fun unlinkedUsersCanConnectWithoutDisclosingDrafts() {
        var route:Route?=null
        compose.setContent {
            SriSuTheme {
                LivingContent(LivingState(me,loading=false),false,{},{},{},{route=it},{},{})
            }
        }
        compose.onNodeWithText("THIS WEEK · PRIVATE DRAFT").assertExists()
        compose.onNodeWithText("Us").performClick()
        compose.onNodeWithText("Our language").assertDoesNotExist()
        compose.onNodeWithText("Find your partner").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(ChatNav.PartnerFlow,route) }
    }

    @Test fun privateDetailsNeverCarryOverAndPhraseOffersEditableChat() {
        val profile=me.copy(
            audience="10:11", me=PersonalSide(mapOf("birthday" to LittleDetail("Personal",false))),
            partner=PersonalSide(),couple=CoupleProfile(3,"member",true,
                members=listOf(CoupleMember(1,"Asha"),CoupleMember(2,"Ravi"))),
            phrases=listOf(OurPhrase("test",2,"Tea","Take a break","Sunday",0)))
        var draft:String?=null
        compose.setContent {
            SriSuTheme(darkTheme=true) {
                LivingContent(LivingState(profile,loading=false),false,{},{},{},{},{draft=it},{})
            }
        }
        compose.onNodeWithText("Birthdays").assertExists()
        compose.onNodeWithText("Ravi").performClick()
        compose.onNodeWithText("Birthdays").assertDoesNotExist()
        compose.onNodeWithText("Us").performClick()
        compose.onNodeWithText("Say it in Chat").performScrollTo().performClick()
        compose.runOnIdle { assertEquals("Tea?",draft) }
    }
}
