package io.github.dottorbooom.trovailsocio.engine

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PartnerKnowledgeTest {
    private val handWithout = cards("AD 3D KD HD JD 7D 6D 5D").toSet()
    private val handWith = cards("3C 3D KD HD JD 7D 6D 5D").toSet()

    @Test
    fun `at the start anybody may have the called card`() {
        val knowledge = Game.start(setup()).partnerKnowledge
        assertEquals(setOf(0, 1, 2, 3, 4), knowledge.possibleHolders)
        assertNull(knowledge.holder)
    }

    @Test
    fun `whoever plays the called card is the partner`() {
        val knowledge = Game.start(setup()).playAll("4D KD 3C").partnerKnowledge
        assertEquals(2, knowledge.partner)
        assertFalse(knowledge.isCallerAlone)
    }

    @Test
    fun `a caller playing the called card is alone`() {
        val knowledge = Game.start(setup()).playAll("3C").partnerKnowledge
        assertTrue(knowledge.isCallerAlone)
        assertEquals(0, knowledge.holder)
        assertNull(knowledge.partner)
    }

    @Test
    fun `I am the partner if I hold the called card`() {
        assertEquals(1, Game.start(setup(me = 1, myHand = handWith)).partnerKnowledge.partner)
    }

    @Test
    fun `I know I am alone if I called my own card`() {
        assertTrue(Game.start(setup(me = 0, myHand = handWith)).partnerKnowledge.isCallerAlone)
    }

    @Test
    fun `I am ruled out only if my hand is known`() {
        val known = Game.start(setup(me = 1, myHand = handWithout)).partnerKnowledge
        assertEquals(setOf(0, 2, 3, 4), known.possibleHolders)
        assertEquals(setOf(0, 1, 2, 3, 4), Game.start(setup(me = 1)).partnerKnowledge.possibleHolders)
    }

    @Test
    fun `before the declaration my hand matters only if it has the called rank`() {
        val handWithTwo = cards("2D 3D KD HD JD 7D 6D 5D").toSet()
        val without = Game.start(blindSetup(me = 1, myHand = handWithout))
        val with = Game.start(blindSetup(me = 1, myHand = handWithTwo))
        assertEquals(setOf(0, 2, 3, 4), without.partnerKnowledge.possibleHolders)
        assertEquals(setOf(0, 1, 2, 3, 4), with.partnerKnowledge.possibleHolders)
    }

    @Test
    fun `declaring a suit whose card was already played reveals the partner`() {
        val blind = Game.start(blindSetup()).playAll("4D AD 2S 3D 7S")
        assertNull(blind.partnerKnowledge.holder)
        assertEquals(2, blind.declareSuit(Suit.SPADE).partnerKnowledge.partner)
        assertNull(blind.declareSuit(Suit.COPPE).partnerKnowledge.holder)
    }

    @Test
    fun `the real holder is never ruled out and undoing removes the certainty`() {
        repeat(300) { seed ->
            val random = Random(seed)
            val hands = deal(random)
            val me = seed % PLAYER_COUNT
            val start = Game.start(setup(me = me, myHand = hands[me]))
            val holder = hands.indexOfFirst { card("3C") in it }
            val states = playOut(start, hands, Suit.COPPE, random)
            states.forEach { state ->
                assertTrue(holder in state.partnerKnowledge.possibleHolders)
                if (state.plays.any { it.card == card("3C") }) assertEquals(holder, state.partnerKnowledge.holder)
            }
            assertEquals(start.partnerKnowledge, states.last().events.fold(states.last()) { g, _ -> g.undo() }.partnerKnowledge)
        }
    }

    @Test
    fun `players without cards left are ruled out in the last trick`() {
        val random = Random(3)
        val calledCard = card("3C")
        val rest = (Card.DECK - calledCard).shuffled(random)
        val lastFour = playOutKeeping(calledCard, rest)
        assertEquals(39, lastFour.plays.size)
        assertEquals(lastFour.currentPlayer, lastFour.partnerKnowledge.holder)
    }

    /** Plays every card but [kept]: whoever still has to play must be holding it. */
    private fun playOutKeeping(kept: Card, others: List<Card>): Game {
        assertFalse(kept in others)
        return others.fold(Game.start(setup())) { game, card -> game.play(card) }
    }

    @Test
    fun `I can rule myself out without entering my hand`() {
        val ruledOut = Game.start(setup(me = 1).copy(iDontHaveCalledCard = true))
        assertEquals(setOf(0, 2, 3, 4), ruledOut.partnerKnowledge.possibleHolders)
        assertEquals(setOf(0, 1, 2, 3, 4), Game.start(setup(me = 1)).partnerKnowledge.possibleHolders)
        // A caller who does not have the called card is not alone.
        val caller = Game.start(setup(me = 0).copy(iDontHaveCalledCard = true))
        assertEquals(setOf(1, 2, 3, 4), caller.partnerKnowledge.possibleHolders)
    }

    @Test
    fun `ruling myself out excludes the twos I play in a blind trick, and the declaration may contradict me`() {
        val blind = Game.start(blindSetup(me = 2).copy(iDontHaveCalledCard = true)).playAll("4D AD 2S 3D 7S")
        assertEquals(setOf(0, 1, 3, 4), blind.partnerKnowledge.possibleHolders)
        assertEquals(0.0, PartnerEstimator().estimate(blind).holderProbabilities[2])
        assertIllegal(IllegalMove.CALLED_CARD_RULED_OUT) { blind.declareSuit(Suit.SPADE) }
        assertEquals(2, blind.admitCalledCard().declareSuit(Suit.SPADE).partnerKnowledge.partner)
        assertEquals(setOf(0, 1, 3, 4), blind.declareSuit(Suit.COPPE).partnerKnowledge.possibleHolders)
    }

    @Test
    fun `I cannot get the called card after saying I do not have it, unless I take that back`() {
        val start = Game.start(setup(me = 2).copy(iDontHaveCalledCard = true))
        val before = start.playAll("4D KD")
        assertIllegal(IllegalMove.CALLED_CARD_RULED_OUT) { before.play(card("3C")) }
        assertIllegal(IllegalMove.CALLED_CARD_RULED_OUT) { before.play(card("3C"), player = 3).correctPlayer(2, 2) }
        val admitted = before.admitCalledCard()
        assertEquals(before.events, admitted.events)
        assertEquals(2, admitted.play(card("3C")).partnerKnowledge.partner)
        assertEquals(3, before.playAll("5D 3C").partnerKnowledge.partner)
    }

    @Test
    fun `I cannot be left with the called card as the last one either`() {
        val rest = (Card.DECK - card("3C")).shuffled(Random(3))
        val almost = rest.dropLast(1).fold(Game.start(setup())) { game, card -> game.play(card) }
        val me = almost.play(rest.last()).currentPlayer!!
        val ruledOut = Game.restore(almost.setup.copy(me = me, iDontHaveCalledCard = true), almost.events)
        assertIllegal(IllegalMove.CALLED_CARD_RULED_OUT) { ruledOut.play(rest.last()) }
        assertEquals(me, ruledOut.admitCalledCard().play(rest.last()).partnerKnowledge.holder)
    }

    @Test
    fun `someone who really lacks the called card is never contradicted`() {
        repeat(200) { seed ->
            val random = Random(seed)
            val hands = deal(random)
            val holder = hands.indexOfFirst { card("3C") in it }
            val me = (holder + 1 + seed % 4) % PLAYER_COUNT
            val states = playOut(Game.start(setup(me = me).copy(iDontHaveCalledCard = true)), hands, Suit.COPPE, random)
            assertEquals(GamePhase.FINISHED, states.last().phase)
            states.forEach { assertTrue(me !in it.partnerKnowledge.possibleHolders && holder in it.partnerKnowledge.possibleHolders) }
        }
    }

    @Test
    fun `only a user without a hand can rule themselves out`() {
        assertFailsWith<IllegalArgumentException> { setup().copy(iDontHaveCalledCard = true) }
        val hand = cards("4D 5D 6D 7D JD HD KD AD").toSet()
        assertFailsWith<IllegalArgumentException> { setup(me = 1, myHand = hand).copy(iDontHaveCalledCard = true) }
    }
}
