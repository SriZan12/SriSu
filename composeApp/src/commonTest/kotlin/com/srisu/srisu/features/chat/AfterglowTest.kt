package com.srisu.srisu.features.chat

import androidx.lifecycle.viewModelScope
import com.srisu.srisu.core.session.SessionStorage
import com.srisu.srisu.features.chat.matrix.*
import com.srisu.srisu.features.chat.matrix.presentation.*
import com.srisu.srisu.features.couplechat.presentation.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import kotlin.test.*
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

@OptIn(ExperimentalCoroutinesApi::class)
class AfterglowTest {
    @Test fun exactLocalCues() {
        val prefs = GlowPrefs()
        GlowKind.entries.forEach { assertEquals(it, prefs.match(it.phrase)) }
        assertEquals(GlowKind.LOVE, prefs.match(" म तिमीलाई माया गर्छु। "))
        assertEquals(GlowKind.MISS, prefs.match("Timro yaad aayo!"))
        assertEquals(GlowKind.LOVE, prefs.match("Ma timilai maya garchu"))
        for (text in listOf("I do not love you", "I love you?", "Don’t miss you 💕", "Not our song", "I love you more?", "Hi ❤️")) {
            assertNull(prefs.match(text))
        }
        val custom = prefs.copy(phrase = "Two cups", custom = GlowKind.KISS)
        assertEquals(GlowKind.KISS, custom.match(" TWO CUPS "))
        assertNull(custom.match("Two cups please"))
        assertNull(custom.copy(mode = GlowMode.Off).match("Two cups"))
    }

    @Test fun excludesHistoryReplaysEditsAndDisabledArrivals() {
        val room = ChatFixtures.empty().copy(accountId = 3L)
        val arrival = MatrixChatMessage("new", "I miss you", "@other:test", false, 120, MatrixMessageDelivery.SENT)
        val tracker = RomanticArrivalTracker(100)
        assertTrue(tracker.accept(room).isEmpty())
        val changed = room.copy(messages = listOf(arrival.copy(id = "edit", edited = true),
            arrival.copy(id = "gone", deleted = true), arrival.copy(id = "missing", unavailable = true), arrival))
        assertEquals(GlowKind.MISS, tracker.accept(changed).single().kind)
        assertTrue(tracker.accept(changed).isEmpty())
        val muted = room.copy(messages = listOf(arrival.copy(id = "muted")))
        assertTrue(tracker.accept(muted, GlowPrefs(mode = GlowMode.Off)).isEmpty())
        assertTrue(tracker.accept(muted).isEmpty())
        tracker.accept(ChatFixtures.loading())
        assertTrue(tracker.accept(changed).isEmpty())
    }

    @Test fun handlesLateDecryptionOnceAndOnlyForFreshArrivals() {
        val room = ChatFixtures.empty().copy(accountId = 3L)
        val clock = TestTimeSource()
        val tracker = RomanticArrivalTracker(100, clock)
        fun snapshot(id: String, encrypted: Boolean) = room.copy(messages = listOf(
            MatrixChatMessage(id, if (encrypted) "" else "I miss you", "@other:test", false,
                if (id == "history") 99 else 120, MatrixMessageDelivery.SENT, unavailable = encrypted)
        ))
        assertTrue(tracker.accept(snapshot("history", true)).isEmpty())
        assertTrue(tracker.accept(snapshot("history", false)).isEmpty())
        assertTrue(tracker.accept(snapshot("live", true)).isEmpty())
        assertTrue(tracker.accept(snapshot("live", true)).isEmpty())
        assertEquals(GlowKind.MISS, tracker.accept(snapshot("live", false)).single().kind)
        assertTrue(tracker.accept(snapshot("live", false)).isEmpty())
        assertTrue(tracker.accept(snapshot("expired", true)).isEmpty())
        clock += 6.seconds
        assertTrue(tracker.accept(snapshot("expired", false)).isEmpty())
        assertTrue(tracker.accept(snapshot("muted", true), GlowPrefs(mode = GlowMode.Off)).isEmpty())
        assertTrue(tracker.accept(snapshot("muted", false)).isEmpty())
    }

    @Test fun scopesPreferencesAndProtectsExistingDraft() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val values = mutableMapOf<String, String>()
        val storage = object : SessionStorage {
            override fun saveSession(credentials: String, sessionKey: String) { values[sessionKey] = credentials }
            override fun getSession(sessionKey: String) = values[sessionKey]
            override fun clearSession(): Boolean { values.clear(); return true }
            override fun clearOnReinstall(key: String) = Unit
        }
        val state = ChatFixtures.empty().copy(accountId = 1L)
        val repo = ChatFixtureRepository(state)
        val vm = SecureChatViewModel(repo, storage = storage)
        try {
            vm.openRoom(state.roomId)
            runCurrent()
            val choice = GlowPrefs(ChatPaper.MOON, .56f, GlowMode.Gentle, "Two cups")
            vm.changeGlow(choice)
            vm.usePhrase("Unsaved words")
            vm.usePhrase(GlowKind.NIGHT.phrase)
            vm.sendHug()
            runCurrent()
            assertTrue(repo.sent.isEmpty())
            assertEquals("Unsaved words", vm.messageInput.value)
            vm.closeRoom()
            vm.openRoom(state.roomId)
            runCurrent()
            assertEquals(choice, vm.glow.value)
            vm.closeRoom()
            repo.state.value = state.copy(accountId = 2)
            vm.openRoom(state.roomId)
            runCurrent()
            assertEquals(GlowPrefs(), vm.glow.value)
            vm.sendHug()
            runCurrent()
            assertEquals(listOf("Sending you a hug 🤍"), repo.sent)
        } finally {
            vm.closeRoom()
            vm.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }
}
