package io.github.dottorbooom.trovailsocio.engine

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CardCountTest {
    @Test
    fun `points go to the winner of each trick`() {
        val game = Game.start(setup()).playAll("4D KD 3D 7D HD").playAll("AS 2C JS 4S AB")
        assertEquals(listOf(0, 0, 17, 24, 0), game.pointsByPlayer)
        assertEquals(17, game.callerSidePoints(holder = 2))
        assertEquals(0, game.callerSidePoints(holder = 0))
    }

    @Test
    fun `the trick in progress is not counted yet`() {
        assertEquals(0, Game.start(setup()).playAll("AD 3D").pointsByPlayer.sum())
    }

    @Test
    fun `remaining cards, trumps and loads are counted`() {
        val game = Game.start(setup()).playAll("AD 3C 2C 5S")
        assertEquals(36, game.remainingCards.size)
        assertEquals(cards("AC KC HC JC 7C 6C 5C 4C").toSet(), game.remainingTrumps?.toSet())
        assertEquals(cards("3D AC AS 3S AB 3B").toSet(), game.remainingLoads.toSet())
    }

    @Test
    fun `trumps are unknown until the suit is declared`() {
        assertNull(Game.start(blindSetup()).remainingTrumps)
        assertNull(Game.start(setup()).myRemainingCards)
    }

    @Test
    fun `the result depends on the target and is known only at the end`() {
        repeat(200) { seed ->
            val random = Random(seed)
            val hands = deal(random)
            val states = playOut(Game.start(setup(calledRank = Rank.TWO, target = 65)), hands, Suit.COPPE, random)
            states.dropLast(1).forEach { assertNull(it.callerSideWon) }
            val end = states.last()
            val side = setOf(0, hands.indexOfFirst { card("2C") in it })
            val points = end.tricks.filter { it.winner in side }.sumOf { it.points }
            assertEquals(points >= 65, end.callerSideWon)
        }
    }
}
