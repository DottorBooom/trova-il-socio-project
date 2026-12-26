package io.github.dottorbooom.trovailsocio.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GameSetupTest {
    private val hand = cards("AD 3D KD HD JD 7D 6D 5D").toSet()

    @Test
    fun `play is counterclockwise by default`() {
        assertEquals(listOf(1, 0, 4, 3, 2), setup(rules = GameRules()).turnOrderFrom(1))
    }

    @Test
    fun `play can be clockwise`() {
        assertEquals(listOf(3, 4, 0, 1, 2), setup().turnOrderFrom(3))
    }

    @Test
    fun `by default the first trick is blind only when the two is called at 70 or more`() {
        assertTrue(setup(calledRank = Rank.TWO, calledSuit = null, target = 70).isFirstTrickBlind)
        assertFalse(setup(calledRank = Rank.TWO, target = 69).isFirstTrickBlind)
        val anyRaise = CLOCKWISE.copy(raiseOnlyOnTwo = false)
        assertFalse(setup(calledRank = Rank.FOUR, target = 70, rules = anyRaise).isFirstTrickBlind)
    }

    @Test
    fun `the blind trick rule is configurable`() {
        val never = CLOCKWISE.copy(blindFirstTrick = BlindFirstTrick.NEVER)
        val always = CLOCKWISE.copy(blindFirstTrick = BlindFirstTrick.ALWAYS)
        val from80 = CLOCKWISE.copy(blindMinTarget = 80)
        assertFalse(setup(calledRank = Rank.TWO, target = 90, rules = never).isFirstTrickBlind)
        assertTrue(setup(calledSuit = null, rules = always).isFirstTrickBlind)
        assertFalse(setup(calledRank = Rank.TWO, target = 79, rules = from80).isFirstTrickBlind)
    }

    @Test
    fun `the suit must be missing exactly when the first trick is blind`() {
        assertFailsWith<IllegalArgumentException> { setup(calledSuit = null) }
        assertFailsWith<IllegalArgumentException> { setup(calledRank = Rank.TWO, target = 70) }
    }

    @Test
    fun `by default only the two can be called with a raised target`() {
        assertFailsWith<IllegalArgumentException> { setup(calledRank = Rank.FOUR, target = 62) }
        assertEquals(62, setup(calledRank = Rank.TWO, target = 62).target)
    }

    @Test
    fun `invalid setups are rejected`() {
        assertFailsWith<IllegalArgumentException> { GameSetup(NAMES.take(4), 0, Rank.ACE, Suit.COPPE, 0) }
        assertFailsWith<IllegalArgumentException> { setup(caller = 5) }
        assertFailsWith<IllegalArgumentException> { setup(opener = -1) }
        assertFailsWith<IllegalArgumentException> { setup(me = 5) }
        assertFailsWith<IllegalArgumentException> { setup(target = 60) }
        assertFailsWith<IllegalArgumentException> { setup(target = 121) }
        assertFailsWith<IllegalArgumentException> { setup(me = 0, myHand = hand.take(7).toSet()) }
        assertFailsWith<IllegalArgumentException> { setup(me = null, myHand = hand) }
    }
}
