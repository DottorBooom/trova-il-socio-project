package io.github.dottorbooom.trovailsocio.engine

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals

class GameCodecTest {
    @Test
    fun `every moment of a game survives saving and loading`() {
        val random = Random(2)
        val hands = deal(random)
        for (start in listOf(setup(), blindSetup(), setup(me = 3, myHand = hands[3], rules = GameRules()))) {
            for (state in playOut(Game.start(start), hands, Suit.SPADE, random)) {
                val restored = GameCodec.decode(GameCodec.encode(state))
                assertEquals(state, restored)
                assertEquals(state.tricks, restored.tricks)
            }
        }
    }

    @Test
    fun `corrections and unusual names are kept`() {
        val names = listOf("Zoë = 1", "", "a:b #c", "  spaces ", "Nicolò\nx")
        val game = Game.start(setup().copy(players = names)).playAll("4D KD").play(card("AS"), player = 4).correctPlayer(0, 2)
        val restored = GameCodec.decode(GameCodec.encode(game))
        assertEquals(game, restored)
        assertEquals(names, restored.setup.players)
        assertEquals(listOf(2, 3, 4), restored.plays.map { it.player })
    }

    @Test
    fun `ruling myself out is saved, and older saves without it still open`() {
        val game = Game.start(setup(me = 1).copy(iDontHaveCalledCard = true)).playAll("4D KD")
        val saved = GameCodec.encode(game)
        assertEquals(game, GameCodec.decode(saved))
        val older = saved.lines().filterNot { it.startsWith("me.ruledOut") }.joinToString("\n")
        assertNotEquals(saved, older)
        assertEquals(false, GameCodec.decode(older).setup.iDontHaveCalledCard)
    }

    @Test
    fun `damaged saves are rejected`() {
        val saved = GameCodec.encode(Game.start(setup()).playAll("4D KD"))
        val damages = listOf("caller=0" to "caller=9", "events=card" to "events=cart", "card\\:" to "card\\:99")
        for (damaged in listOf("", "hello") + damages.map { (from, to) -> saved.replace(from, to).also { assertNotEquals(saved, it) } }) {
            assertFailsWith<IllegalArgumentException> { GameCodec.decode(damaged) }
        }
    }
}
