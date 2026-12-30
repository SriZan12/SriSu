package com.srisu.srisu.features.explore

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import com.srisu.srisu.features.coupleprofile.data.*
import com.srisu.srisu.features.coupleprofile.presentation.*
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.srisu.srisu.features.explore.data.*
import com.srisu.srisu.features.explore.presentation.*
import com.srisu.srisu.features.moments.MomentFixtures
import com.srisu.srisu.navigation.navhost.*
import org.jetbrains.compose.resources.ExperimentalResourceApi
import srisu.composeapp.generated.resources.Res

/** Synthetic render data only; never injected into the production application. */
@OptIn(ExperimentalResourceApi::class)
@Composable fun ExploreRenderFixture(name:String) {
    val faved=name.startsWith("faves") || name=="manage" || name=="no-active"
    val card=FakeExplore.card(10).copy(preview=FakeExplore.card(10).preview.copy(
        caption="A slow morning, a new trail, and time for the two of us.",photos=listOf(MomentFixtures.photo),createdAt="2026-10-22T04:00:00Z"),
        couple=ExploreCouple(10,"Maya & Kiran",listOf("avatar1","avatar2"),sharedInterests=listOf("Hiking", "Sunrises")),
        previews=(1L..3).map {FakeExplore.card(10).preview.copy(id=it+100,caption=listOf("City day out","Worth the climb","Morning light")[(it-1).toInt()],photos=listOf(MomentFixtures.photo),createdAt="2026-10-22T04:00:00Z")},
        isFaved=faved,reason="From your selected city",hasUnopened=name!="caught-up").let { sample ->
        if (name.endsWith("-single")) sample.copy(previews=sample.previews.take(1)) else sample
    }
    if (name.startsWith("visitor")) {
        val profile=CoupleProfile(id=10,viewer="visitor",canFave=true,canViewMoments=true,
            publishedSections=listOf("identity","story","song","date","interests","cover"),
            members=listOf(CoupleMember(123,"Maya","photo"),CoupleMember(234,"Kiran","photo")),
            cover=CoupleCover("photo"),daysTogether=730,
            story=listOf(StoryAnswer(123,"how_met","Same trekking group, wrong tent")),
            interests=CoupleInterests(listOf("Hiking","Sunrises","Bad puns")),
            song=CoupleSong("Yo Mann Ta Mero","Arthur Gunn"))
        val photo by produceState<ByteArray?>(null) { value=Res.readBytes("drawable/will.jpg") }
        TheirPage(CoupleProfileState(profile=profile,images=photo?.let {mapOf("photo" to it)}.orEmpty()),
            profile,rememberScrollState(),{},{},{},{},{},{_,_->},null) {
            androidx.compose.material3.Text("Today")
            PrintRow(card.previews,{Res.readBytes("drawable/will.jpg")},{})
        }
        return
    }
    val cards=if(name=="global") listOf(card)+listOf("Travel","Photography","Coffee","Gardening","Food").mapIndexed { index, topic ->
        card.copy(couple=card.couple.copy(id=11L+index,displayName=listOf("Mina & Anil","Riya & Dev","Kiran & Sam","Jo & Kim","Avi & Nina")[index],
            sharedInterests=listOf(topic)),previews=card.previews.take(if(index%2==0) 1 else 2))
    } else listOf(card)
    val feed=ExploreFeed(cards,loaded=true,fresh=true,coverage="local",serverTime=MomentFixtures.NOW)
    val selected=when(name) {
        "loading"->ExploreFeed(loading=true)
        "error"->ExploreFeed(error="Unable to connect. Check your connection.")
        "faves-empty"->feed.copy(cards=emptyList(),emptyReason="no_faves")
        "no-active"->feed.copy(cards=emptyList(),emptyReason="no_active_fave_moments")
        else->feed
    }
    var state by remember {mutableStateOf(ExploreState(section=if(faved) "faves" else "global",active=true,myInterests=setOf("hiking"),
        interests=listOf(ExploreInterest(1,"Hiking","outdoors"),ExploreInterest(2,"Momo","food"),ExploreInterest(3,"Sunrises","outdoors")),savedTotal=2,
        global=if(faved) feed else selected,faves=if(faved) selected else feed,
        managing=name=="manage",library=SavedLibrary(listOf(SavedCouple(10,card.couple,true,false),SavedCouple(11,available=false)),loaded=true),
        preferences=when(name) {
            "saving"->mapOf(10L to FaveStatus(false,desired=true,pending=true))
            "retry"->mapOf(10L to FaveStatus(false,desired=true,error="Couldn’t save your Fave. Please retry."))
            else->mapOf(10L to FaveStatus(faved))
        }))}
    Scaffold(bottomBar={AppBottomBar({},null,false)}) {padding->
        Box(Modifier.fillMaxSize().padding(padding)) {
            ExploreContent(state,{state=state.copy(section=it)},{},{},{},{state=state.copy(managing=it)},{},
                {id,value->state=state.copy(preferences=state.preferences+(id to FaveStatus(value)))},{},{},{},{},{Res.readBytes("drawable/will.jpg")},onBack={},onQuery={state=state.copy(query=it)},onInterest={state=state.copy(interestId=it,global=feed.copy(cards=if(it==null) cards else cards.filter {c-> "Hiking" in c.couple.sharedInterests}))},onChat={},onCreate={},onTab={},unreadCount=3,unseen=true,
                partnerName="Sam",startOnOurs=name.startsWith("together"),youTwo={
                    if (!name.startsWith("together")) androidx.compose.material3.Text("Your shared Moments")
                    else androidx.compose.foundation.layout.Column(Modifier.padding(androidx.compose.foundation.layout.PaddingValues(com.srisu.srisu.theme.SriSuSpacing.gutter))) {
                        val empty = name.endsWith("empty")
                        TogetherGallery(MomentFixtures.home.couple!!.members.map { if(empty) it.copy(activeCount=0,unseenCount=0) else it },
                            1,3,if(empty) listOf(null,null) else listOf(MomentFixtures.mine,MomentFixtures.partner.copy(visibility="public")),
                            { Res.readBytes("drawable/will.jpg") },{},{},{},{_,_->})
                    }
                })
        }
    }
}
