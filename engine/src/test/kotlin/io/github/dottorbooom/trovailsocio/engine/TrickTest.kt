package io.github.dottorbooom.trovailsocio.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TrickTest {
    private fun winner(text: String, trump: Suit?): Int? =
        winningPlay(cards(text).mapIndexed(::Play), trump)?.player

    @Test
    fun `without trumps the highest card of the led suit wins`() {
        assertEquals(2, winner("4D KD 3D 7D HD", Suit.COPPE))
    }

    @Test
    fun `higher cards of other suits do not win`() {
        assertEquals(0, winner("2D AS AB 3S 3B", Suit.COPPE))
    }

    @Test
    fun `the lowest trump beats the ace of the led suit`() {
        assertEquals(3, winner("AD 3D KD 2C HD", Suit.COPPE))
    }

    @Test
    fun `the highest trump wins, whatever the order`() {
        assertEquals(1, winner("AD 7C 2C 6C 3D", Suit.COPPE))
        assertEquals(4, winner("2C 4C 5C 6C 7C", Suit.COPPE))
        assertEquals(0, winner("AC 3C KC HC JC", Suit.COPPE))
    }

    @Test
    fun `three beats king and seven beats six`() {
        assertEquals(1, winner("KD 3D", Suit.COPPE))
        assertEquals(0, winner("7D 6D", Suit.COPPE))
    }

    @Test
    fun `with no trump suit only the led suit counts`() {
        assertEquals(0, winner("4D AC AS AB 2D", null))
    }

    @Test
    fun `nobody wins an empty trick`() {
        assertNull(winningPlay(emptyList(), Suit.COPPE))
    }
}
