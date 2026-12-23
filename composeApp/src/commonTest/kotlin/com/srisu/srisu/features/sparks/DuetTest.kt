package com.srisu.srisu.features.sparks

import com.srisu.srisu.features.sparks.data.*
import com.srisu.srisu.features.sparks.presentation.*
import kotlin.test.*

class DuetTest {
    private val question = SparkQuestion("playful-1-v2", "playful", "Who?", listOf("@members"))
    private val deck = SparkDeck("playful", "Playful", "", listOf(question))
    private val home = SparkFixtures.home.copy(decks = listOf(deck))
    private val state = SparkState(home = home, account = 1,
        session = SparkFixtures.session.copy(questionId = question.id, deck = question.deck))

    @Test fun guessIsNotAnAnswerAndNeverLeavesTheDevice() {
        assertNull(state.copy(draft = SparkDraft("Note", guess = 1)).reply())
        val picked = state.copy(draft = SparkDraft("Note", pick = 0, guess = 1))
        assertEquals("① Me\nNote", picked.reply())
        assertEquals(picked.reply(), picked.copy(draft = picked.draft.copy(guess = null)).reply())
        assertEquals("Alex · Note", state.copy(account = 2).pretty(picked.reply()!!))
        assertEquals("Sunshine · Note", state.copy(account = 2, home = home.copy(
            members = listOf(SparkMember(1, "Sunshine"), SparkMember(2, "Sam")))).pretty(picked.reply()!!))
    }

    @Test fun limitIncludesPickAndLegacyLettersStayReadable() {
        assertNull(state.copy(draft = SparkDraft("a".repeat(SPARK_ANSWER_LIMIT), pick = 0)).reply())
        assertNull(state.copy(draft = SparkDraft(pick = 7)).reply())
        assertEquals("A note", state.pretty("A note"))
        assertNull(state.pickOf("A note"))
        assertEquals("a", state.copy(session = SparkFixtures.session, draft = SparkDraft(" a ")).reply())
    }

    @Test fun privateCatalogueCannotAppearInSearchOrFollowUps() {
        val secret = SparkQuestion("intimacy-1-v2", "intimacy", "Private")
        val decks = listOf(deck, SparkDeck("intimacy", "Intimacy", "", listOf(secret)))
        val round = SparkFixtures.session.copy(questionId = secret.id, deck = secret.deck, question = "A private Duet")
        assertEquals(listOf(question), questionMatches(decks, ""))
        assertTrue(questionMatches(decks, "Private").isEmpty())
        assertEquals(round.question, home.copy(decks = decks).promptText(round))
        assertEquals(secret.text, home.copy(decks = decks, intimacy = DuetAccess(true,true,true)).promptText(round))
        assertNull(duetFollowUp(secret.id))
        assertNotNull(duetFollowUp(question.id))
    }
}
