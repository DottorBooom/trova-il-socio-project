package io.github.dottorbooom.trovailsocio.engine

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GameTest {
    private val game = Game.start(setup())

    @Test
    fun `turns follow the direction and the winner opens the next trick`() {
        assertEquals(0, game.currentPlayer)
        val afterOne = game.playAll("4D")
        assertEquals(1, afterOne.currentPlayer)
        val afterTrick = afterOne.playAll("KD 3D 7D HD")
        assertEquals(2, afterTrick.tricks.single().winner)
        assertEquals(2, afterTrick.currentPlayer)
        assertEquals(listOf(2, 3, 4, 0, 1), afterTrick.playAll("2S 4S 5S 6S 7S").tricks[1].plays.map { it.player })
    }

    @Test
    fun `turns go backwards when playing counterclockwise`() {
        val trick = Game.start(setup(opener = 1, rules = GameRules())).playAll("4D KD 3D 7D HD").tricks.single()
        assertEquals(listOf(1, 0, 4, 3, 2), trick.plays.map { it.player })
        assertEquals(4, trick.winner)
    }

    @Test
    fun `the current leader changes during the trick`() {
        assertNull(game.currentLeader)
        assertEquals(0, game.playAll("4D").currentLeader?.player)
        assertEquals(1, game.playAll("4D KD").currentLeader?.player)
        assertEquals(1, game.playAll("4D KD AS").currentLeader?.player)
        assertEquals(3, game.playAll("4D KD AS 2C").currentLeader?.player)
        assertNull(game.playAll("4D KD AS 2C 5D").currentLeader)
    }

    @Test
    fun `illegal plays are rejected`() {
        assertIllegal(IllegalMove.CARD_ALREADY_PLAYED) { game.playAll("4D 4D") }
        assertIllegal(IllegalMove.PLAYER_ALREADY_IN_TRICK) { game.playAll("4D").play(card("5D"), player = 0) }
        assertIllegal(IllegalMove.NO_SUCH_PLAYER) { game.play(card("5D"), player = 5) }
        assertIllegal(IllegalMove.SUIT_DECLARATION_NOT_EXPECTED) { game.declareSuit(Suit.SPADE) }
    }

    @Test
    fun `cards must be consistent with my hand`() {
        val mine = Game.start(setup(me = 1, myHand = cards("AD 3D KD HD JD 7D 6D 5D").toSet()))
        assertIllegal(IllegalMove.CARD_IS_IN_MY_HAND) { mine.playAll("AD") }
        assertIllegal(IllegalMove.CARD_NOT_IN_MY_HAND) { mine.playAll("4D 2D") }
        assertEquals(cards("AD 3D KD HD JD 7D 6D").toSet(), mine.playAll("4D 5D").myRemainingCards?.toSet())
    }

    @Test
    fun `a player can be given explicitly and the others follow`() {
        val outOfTurn = game.playAll("4D").play(card("5D"), player = 3).playAll("6D 7D JD")
        assertEquals(listOf(0, 3, 1, 2, 4), outOfTurn.tricks.single().plays.map { it.player })
    }

    @Test
    fun `correcting the opener shifts the players assigned automatically`() {
        val corrected = game.playAll("4D KD 3D").correctPlayer(0, player = 2)
        assertEquals(listOf(2, 3, 4), corrected.plays.map { it.player })
        assertEquals(2, corrected.tricks.single().opener)
        assertEquals(0, corrected.currentPlayer)
    }

    @Test
    fun `a correction in an earlier trick changes the following ones`() {
        val before = game.playAll("4D KD 3D 7D HD 2S 4S")
        assertEquals(listOf(2, 3), before.tricks[1].plays.map { it.player })
        val corrected = before.correctPlayer(2, player = 4)
        assertEquals(4, corrected.tricks[0].winner)
        assertEquals(listOf(4, 0), corrected.tricks[1].plays.map { it.player })
        assertEquals(before, corrected.undo())
    }

    @Test
    fun `impossible corrections are rejected`() {
        val started = game.playAll("4D KD")
        assertIllegal(IllegalMove.NO_SUCH_PLAY) { started.correctPlayer(2, player = 1) }
        assertIllegal(IllegalMove.NO_SUCH_PLAYER) { started.correctPlayer(0, player = 7) }
        assertIllegal(IllegalMove.PLAYER_ALREADY_IN_TRICK) { started.correctPlayer(1, player = 0) }
    }

    @Test
    fun `undo reverts every operation back to the start`() {
        val random = Random(1)
        val states = playOut(Game.start(blindSetup()), deal(random), Suit.SPADE, random)
        assertEquals(42, states.size)
        var current = states.last()
        for (expected in states.dropLast(1).asReversed()) {
            assertTrue(current.canUndo)
            current = current.undo()
            assertEquals(expected, current)
            assertEquals(expected.tricks, current.tricks)
            assertEquals(expected.currentPlayer, current.currentPlayer)
            assertEquals(expected.phase, current.phase)
        }
        assertFalse(current.canUndo)
        assertEquals(current, current.undo())
    }

    @Test
    fun `a blind trick is settled by the suit declared afterwards`() {
        val blind = Game.start(blindSetup()).playAll("4D AD 2S 3D 7S")
        assertEquals(GamePhase.AWAITING_SUIT, blind.phase)
        assertNull(blind.currentPlayer)
        assertNull(blind.tricks.single().winner)
        assertEquals(listOf(0, 0, 0, 0, 0), blind.pointsByPlayer)
        assertIllegal(IllegalMove.SUIT_NOT_DECLARED) { blind.playAll("5D") }

        val spade = blind.declareSuit(Suit.SPADE)
        assertEquals(4, spade.tricks.single().winner)
        assertEquals(4, spade.currentPlayer)
        assertEquals(card("2S"), spade.calledCard)
        assertEquals(1, blind.declareSuit(Suit.COPPE).currentPlayer)
        assertIllegal(IllegalMove.SUIT_DECLARATION_NOT_EXPECTED) { spade.declareSuit(Suit.COPPE) }
        assertEquals(blind, spade.undo())
    }

    @Test
    fun `the suit cannot be declared before the blind trick is over`() {
        val blind = Game.start(blindSetup()).playAll("4D AD")
        assertNull(blind.currentLeader)
        assertIllegal(IllegalMove.SUIT_DECLARATION_NOT_EXPECTED) { blind.declareSuit(Suit.SPADE) }
    }

    @Test
    fun `the declared suit can be ignored in the blind trick`() {
        val rules = CLOCKWISE.copy(trumpCountsInBlindTrick = false)
        val partial = Game.start(blindSetup(rules)).playAll("4D AD 2S 3D")
        assertEquals(1, partial.currentLeader?.player)
        val blind = partial.playAll("7S")
        assertEquals(1, blind.tricks.single().winner)
        assertEquals(GamePhase.AWAITING_SUIT, blind.phase)
        val declared = blind.declareSuit(Suit.SPADE)
        assertEquals(1, declared.tricks.single().winner)
        assertEquals(2, declared.playAll("AB 5S 3B KB HB").tricks[1].winner)
    }

    @Test
    fun `random games are always consistent`() {
        repeat(500) { seed ->
            val random = Random(seed)
            val hands = deal(random)
            val suit = Suit.entries.random(random)
            val start = Game.start(if (seed % 2 == 0) setup(calledSuit = suit) else blindSetup())
            val end = playOut(start, hands, suit, random).last()

            assertEquals(GamePhase.FINISHED, end.phase)
            assertEquals(TOTAL_POINTS, end.pointsByPlayer.sum())
            assertEquals(HAND_SIZE, end.completedTricks.size)
            assertTrue(end.remainingCards.isEmpty())
            hands.forEachIndexed { seat, hand ->
                assertEquals(hand, end.plays.filter { it.player == seat }.map { it.card }.toSet())
            }
            assertEquals(end.tricks.dropLast(1).map { it.winner }, end.tricks.drop(1).map { it.opener })
            assertEquals(end.tricks, Game.restore(end.setup, end.events).tricks)
            assertIllegal(IllegalMove.GAME_FINISHED) { end.play(card("AD")) }
        }
    }
}
