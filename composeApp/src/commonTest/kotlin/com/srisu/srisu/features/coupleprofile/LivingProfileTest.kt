package com.srisu.srisu.features.coupleprofile

import com.srisu.srisu.core.data.remote.ApiJson
import com.srisu.srisu.features.coupleprofile.data.*
import com.srisu.srisu.features.coupleprofile.presentation.friendlyDate
import kotlinx.serialization.json.*
import kotlin.test.*
import kotlin.time.Instant

class LivingProfileTest {
    @Test fun unlinkedHasNoPartnerOrRevealedRound() {
        val p=ApiJson.decodeFromString<LivingProfile>(
            """{"account":2,"revision":0,"audience":"","name":"Anu","username":"anu","me":{"details":{}},"round_id":0}"""
        )
        assertNull(p.partner)
        assertNull(p.other)
        assertFalse(p.resolved)
        assertFalse(p.findDetails)
    }

    @Test fun aNoteFailsClosedAtExpiryOrWithMalformedTimestamp() {
        val instant=Instant.parse("2027-01-01T13:00:00Z")
        val side=PersonalSide(note="Tea?",expires="2027-01-01T13:00:00.001Z")
        assertEquals("Tea?",side.currentNote(instant))
        for(expired in listOf(instant.toString(), null,"bad","2026-12-30T13:00:00Z"))
            assertEquals("",side.copy(expires=expired).currentNote(instant))
    }

    @Test fun changesAreBoundToTheProfileAndRoundThatOpenedTheForm() {
        val p=ApiJson.decodeFromString<LivingProfile>("""{
            "account":2,"revision":4,"audience":"11:12","name":"Anu","username":"anu",
            "me":{"details":{"usual":{"text":"tea","shared":false}}},"partner":{"details":{}},
            "couple":{"id":7,"can_edit":true,"viewer":"member","members":[{"id":8,"name":"Ravi"},{"id":2,"name":"Anu"}]},
            "sealed":false,"resolved":false,"round_id":6,"matches":[],
            "phrases":[{"id":"one","title":"Another block?","meaning":"Walk","origin":"Park","author":8,"art":0}]
        }""")
        assertEquals(8L,p.other?.id)
        assertEquals(2L,p.self?.id)
        assertEquals("Another block?",p.phrases.single().asQuestion())
        assertEquals("Walk?",p.phrases.single().copy(title="Walk").asQuestion())
        assertEquals(ApiJson.parseToJsonElement("""{"action":"seal","revision":4,"audience":"11:12","round_id":6,"values":{"picks":["bus"]}}"""),
            p.edit("seal", buildJsonObject { putJsonArray("picks"){ add("bus") } }))
    }

    @Test fun displayDateIsNotShiftedByDeviceTimezone() {
        assertEquals("29 Feb 2024",friendlyDate("2024-02-29"))
        assertNull(friendlyDate("2025-02-29"))
    }

    @Test fun visitorPreviewShowsOnlyPublishedFields() {
        val owner=CoupleProfile(3,"member",canEdit=true,publishedSections=listOf("interests"),
            members=listOf(CoupleMember(1,"Anu")),cover=CoupleCover("private"),
            story=listOf(StoryAnswer(1,"Start","Synthetic")),visibleMomentCount=5,planCount=3,
            interests=CoupleInterests(listOf("Music"),listOf("Music","Movies"),listOf("Music","Coffee")))
        assertEquals(CoupleProfile(3,"visitor",publishedSections=listOf("interests"),
            interests=CoupleInterests(listOf("Music"))),owner.forVisitorPreview())
        assertEquals(CoupleProfile(3,"visitor"),owner.copy(publishedSections=emptyList()).forVisitorPreview())
    }
}
