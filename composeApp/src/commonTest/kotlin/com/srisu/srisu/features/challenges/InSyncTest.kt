package com.srisu.srisu.features.challenges

import com.srisu.srisu.features.challenges.data.ChallengeReference
import com.srisu.srisu.features.challenges.presentation.*
import com.srisu.srisu.features.chat.matrix.*
import kotlin.test.*

class InSyncTest {
    @Test fun luckyDipStaggersCapsulesWhileTheDialTurns() {
        assertEquals(585, DrawDuration)
        for (i in 0..13) {
            val delay = (i % 4) * 35f
            assertEquals(0f, capsuleLift(delay, i))
            assertEquals(1f, capsuleLift(delay + 240f, i))
            assertEquals(0f, capsuleLift(delay + 480f, i))
        }
        assertEquals(180f, dialAngle(335f), .1f)
        assertTrue(dialAngle(DrawDuration.toFloat()) in 345f..355f)
    }

    @Test fun drawUsesEveryCollectionAndCannotRepeatWhenAlternativesExist() {
        val state = ChallengeState(home = ChallengeFixtures.home)
        assertEquals(16, state.drawPool().size)
        val match = state.copy(quick = true, apart = true).drawPool()
        assertTrue(match.isNotEmpty() && match.all { it.minutes <= 15 && it.mode != "together" })
        assertNotEquals(match.first(), match.drawAnother(match.first().id))
        assertNull(match.take(0).drawAnother(null))
        assertEquals(match.first(), match.take(1).drawAnother(null))
    }

    @Test fun songsBelongToThisCardsEncryptedThread() {
        val session = ChallengeFixtures.session.copy(roomId = "room", cardEventId = "card")
        val card = MatrixChatMessage("card", "", "sender", false, 1, MatrixMessageDelivery.SENT,
            challengeReference = ChallengeReference(session.id, session.couple))
        val song = MatrixChatMessage("track", "🎶 Test song\nA reason", "sender", false, 2,
            MatrixMessageDelivery.SENT, replyTo = card.id)
        val room = MatrixChatRoomState("room", listOf(card, song), MatrixChatAvailability.Ready(), accountId = 1)
        assertEquals("Test song", room.songsFor(session, 1).partner)
        assertEquals(song.id, room.songsFor(session, 1).partnerEvent)
        assertNull(room.songsFor(session, 2).partner)
        assertNull(room.songsFor(session.copy(id = "another"), 1).partner)
        assertNull(room.copy(messages = listOf(card, song.copy(deleted = true))).songsFor(session, 1).partner)
    }
}
