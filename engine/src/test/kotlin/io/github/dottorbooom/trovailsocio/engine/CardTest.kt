package io.github.dottorbooom.trovailsocio.engine

import kotlin.test.Test
import kotlin.test.assertEquals

class CardTest {
    @Test
    fun `the deck has 40 distinct cards worth 120 points`() {
        assertEquals(40, Card.DECK.toSet().size)
        assertEquals(TOTAL_POINTS, Card.DECK.sumOf { it.points })
    }

    @Test
    fun `card index matches the position in the deck`() {
        Card.DECK.forEachIndexed { position, card -> assertEquals(position, card.index) }
    }

    @Test
    fun `ranks are ordered by strength and have the right points`() {
        val strongestFirst = cards("AD 3D KD HD JD 7D 6D 5D 4D 2D")
        assertEquals(strongestFirst, strongestFirst.sortedByDescending { it.rank })
        assertEquals(listOf(11, 10, 4, 3, 2, 0, 0, 0, 0, 0), strongestFirst.map { it.points })
    }

    @Test
    fun `only aces and threes are loads`() {
        assertEquals(setOf(Rank.ACE, Rank.THREE), Rank.entries.filter { it.isLoad }.toSet())
    }
}
