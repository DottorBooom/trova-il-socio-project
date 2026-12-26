package io.github.dottorbooom.trovailsocio.engine.simulation

import io.github.dottorbooom.trovailsocio.engine.*
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Whether bots play as intended. Nothing here looks at the estimate. */
class BotsTest {
    /** What a bot plays most of the times, leaving slips aside. */
    private fun usual(game: Game, hand: String, bot: (Random) -> Bot): Card =
        List(101) { bot(Random(it)).choose(game, cards(hand)) }.groupingBy { it }.eachCount().maxBy { it.value }.key

    private fun usual(game: Game, hand: String, role: Role) =
        usual(game, hand) { random -> HoldoutBot(role, game.currentPlayer!!, random) }

    @Test
    fun `games are complete, legal and always the same for a seed`() {
        for (kind in BotKind.entries) for (seed in 1..40) {
            val end = seat(seed, kind).play().last()
            assertEquals(GamePhase.FINISHED, end.phase)
            assertEquals(end, seat(seed, kind).play().last())
        }
    }

    @Test
    fun `cohorts decide whether the caller is alone`() {
        for (seed in 1..60) {
            assertTrue(seat(seed, BotKind.RANDOM, Cohort.ALONE).let { it.holder == it.setup.caller })
            assertTrue(seat(seed, BotKind.RANDOM, Cohort.WITH_PARTNER).let { it.holder != it.setup.caller })
        }
    }

    // The caller is seat 0, trumps are coppe and the called card is the three.
    @Test
    fun `the last player gives points to a friend and takes them from an opponent`() {
        val callerWins = Game.start(setup(opener = 0)).playAll("KD 4D 5D 6D")
        assertEquals(card("AS"), usual(callerWins, "AS 2B 4C 7S", Role.OPEN_PARTNER))
        assertEquals(card("2B"), usual(callerWins, "AS 2B 4C 7S", Role.COVERT_PARTNER))
        assertEquals(card("AD"), usual(callerWins, "AS AD 2B 4C", Role.DEFENDER))
    }

    @Test
    fun `half a load is given when one player is still to come`() {
        val callerWins = Game.start(setup(opener = 0)).playAll("KD 4D 5D")
        assertEquals(card("KS"), usual(callerWins, "AS KS 2B 4B", Role.OPEN_PARTNER))
        // Nothing beats the ace of trumps.
        val sure = Game.start(setup(opener = 0)).playAll("AC 4D 5D")
        assertEquals(card("AS"), usual(sure, "AS KS 2B 4B", Role.OPEN_PARTNER))
    }

    @Test
    fun `trumps are spent only when there is enough to win`() {
        assertEquals(card("4C"), usual(Game.start(setup(opener = 0)).playAll("AD 4D 5D 6D"), "4C 2B 7S 5S", Role.DEFENDER))
        assertEquals(card("2B"), usual(Game.start(setup(opener = 0)).playAll("7D 4D 5D 6D"), "4C 2B 7S 5S", Role.DEFENDER))
        assertEquals(card("2B"), usual(Game.start(setup(opener = 0)).playAll("KD 4D 5D 6D"), "AC 2B 7S 5S", Role.DEFENDER))
    }

    @Test
    fun `a caller with many trumps leads them`() {
        assertEquals(card("JC"), usual(Game.start(setup(opener = 0)), "AC JC 4C 2B 5S 6S", Role.CALLER))
        assertEquals(card("5S"), usual(Game.start(setup(opener = 0)), "AC KD 5S 6S 7S 2B", Role.CALLER))
    }

    @Test
    fun `partners who delay reveal themselves for good`() {
        var alwaysOpen = 0
        for (seed in 1..400) {
            val bot = DelayedRevealPartnerBot(seat = 1, Random(seed))
            if (bot.isOpen) alwaysOpen++
            var wasOpen = bot.isOpen
            var game = Game.start(setup(opener = 0))
            val deck = (Card.DECK - card("3C")).shuffled(Random(seed))
            for (card in deck.take(25)) {
                if (game.currentPlayer == 1) {
                    bot.choose(game, listOf(card))
                    assertTrue(bot.isOpen || !wasOpen)
                    wasOpen = bot.isOpen
                }
                game = game.play(card)
            }
            assertTrue(wasOpen, "still hidden in the fifth trick")
        }
        assertEquals(0.25, alwaysOpen / 400.0, 0.06)
    }
}
