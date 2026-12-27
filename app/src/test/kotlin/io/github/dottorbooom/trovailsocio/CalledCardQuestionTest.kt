package io.github.dottorbooom.trovailsocio

import io.github.dottorbooom.trovailsocio.engine.Card
import io.github.dottorbooom.trovailsocio.engine.Rank
import io.github.dottorbooom.trovailsocio.engine.Suit
import kotlin.test.Test
import kotlin.test.assertEquals

class CalledCardQuestionTest {
    private val ace = Card(Rank.ACE, Suit.COPPE)
    private val three = Card(Rank.THREE, Suit.COPPE)
    private val handWith = (Suit.entries.map { Card(Rank.ACE, it) } + Suit.entries.map { Card(Rank.FOUR, it) }).toSet()
    private val handWithout = (Suit.entries.map { Card(Rank.FIVE, it) } + Suit.entries.map { Card(Rank.FOUR, it) }).toSet()

    private fun question(me: Int? = 0, caller: Int? = 1, hand: Set<Card> = emptySet(), called: Card? = ace, ruledOut: Card? = null) =
        calledCardQuestion(me, caller, hand, called, ruledOut)

    @Test
    fun `it is asked only to a user without a hand, once the called card is known`() {
        assertEquals(CalledCardQuestion.ASK, question())
        assertEquals(CalledCardQuestion.ASK, question(ruledOut = ace))
        assertEquals(CalledCardQuestion.ASK_CALLER, question(me = 1))
        assertEquals(CalledCardQuestion.NONE, question(me = null))
        assertEquals(CalledCardQuestion.NONE, question(called = null, ruledOut = ace))
        assertEquals(CalledCardQuestion.NONE, question(hand = handWith))
        assertEquals(CalledCardQuestion.NONE, question(hand = handWithout, ruledOut = ace))
    }

    @Test
    fun `a hand entered afterwards wins over the answer`() {
        assertEquals(CalledCardQuestion.CONTRADICTED_BY_HAND, question(hand = handWith, ruledOut = ace))
        assertEquals(CalledCardQuestion.CONTRADICTED_BY_HAND, question(me = 1, hand = handWith, ruledOut = ace))
        // The answer was about another card.
        assertEquals(CalledCardQuestion.NONE, question(hand = handWith, ruledOut = three))
    }
}
