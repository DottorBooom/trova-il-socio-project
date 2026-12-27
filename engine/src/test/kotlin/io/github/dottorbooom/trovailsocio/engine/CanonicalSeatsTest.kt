package io.github.dottorbooom.trovailsocio.engine

import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class CanonicalSeatsTest {
    private val fast = EstimatorConfig.DEFAULT.copy(shownSamples = 250, publicSamples = 250, minEffectiveSamples = 20)

    /** The same table, with everybody moved on by [shift] seats in the list of players. */
    private fun Game.shifted(shift: Int): Game = Game.restore(
        setup.copy(
            players = setup.players.indices.map { setup.players[it.rotated(-shift)] },
            caller = setup.caller.rotated(shift),
            opener = setup.opener.rotated(shift),
            me = setup.me?.rotated(shift),
        ),
        events.map { if (it is GameEvent.CardPlayed) it.copy(player = it.player?.rotated(shift)) else it },
    )

    private fun games(): List<Game> = (0 until 8).map { seed ->
        val random = Random(seed)
        val hands = deal(random)
        val opener = seed % PLAYER_COUNT
        val me = (seed * 2) % PLAYER_COUNT
        val rules = if (seed % 2 == 0) GameRules() else CLOCKWISE
        val setup = when (seed % 4) {
            0 -> setup(caller = 1, opener = opener, rules = rules)
            1 -> setup(caller = 2, opener = opener, me = me, myHand = hands[me], rules = rules)
            2 -> blindSetup(rules, me).copy(caller = 3, opener = opener)
            else -> blindSetup(rules, me, hands[me]).copy(caller = 4, opener = opener)
        }
        playOut(Game.start(setup), hands, Suit.COPPE, random).last { it.plays.size <= 12 }
    }

    @Test
    fun `whoever leads the first trick gets seat 0, and nothing else changes`() {
        for (game in games()) {
            val canonical = game.canonical()
            assertEquals(0, canonical.setup.opener)
            assertEquals(CANONICAL_NAMES, canonical.setup.players)
            fun moved(seat: Int?) = seat?.let { (it - game.openingSeat + 5) % 5 }
            assertEquals(moved(game.setup.caller), canonical.setup.caller)
            assertEquals(moved(game.setup.me), canonical.setup.me)
            assertEquals(game.plays.map { Play(moved(it.player)!!, it.card) }, canonical.plays)
            assertEquals(game.tricks.map { moved(it.winner) }, canonical.tricks.map { it.winner })
            assertEquals(listOf(game.phase, game.trump, moved(game.currentPlayer)), listOf(canonical.phase, canonical.trump, canonical.currentPlayer))
            assertEquals(canonical, canonical.canonical())
        }
    }

    @Test
    fun `where people sit in the list leaves no trace`() {
        for (game in games()) {
            val expected = EstimateTimeline(PartnerEstimator(fast), canonicalSeats = true).update(game)
            for (shift in 1..4) {
                val shifted = game.shifted(shift)
                assertEquals(game.canonical(), shifted.canonical())
                val estimates = EstimateTimeline(PartnerEstimator(fast), canonicalSeats = true).update(shifted)
                assertEquals(expected.map { it.rotated(shift) }, estimates)
            }
        }
    }

    @Test
    fun `the model itself does not depend on the seats, only the random numbers do`() {
        val config = fast.copy(shownSamples = 20_000, publicSamples = 5_000)
        for (game in games().take(4)) {
            val exact = PartnerEstimator(config)
            val start = Game.start(game.setup)
            val before = exact.estimate(start).holderProbabilities
            val now = exact.estimate(game).holderProbabilities
            for (shift in listOf(1, 3)) {
                val other = PartnerEstimator(config)
                // No sampling before the first card: only the order of the sums can change.
                val movedStart = other.estimate(start.shifted(shift)).rotated(-shift).holderProbabilities
                before.zip(movedStart).forEach { (a, b) -> assertEquals(a, b, 1e-12) }
                val moved = other.estimate(game.shifted(shift)).rotated(-shift).holderProbabilities
                val largest = moved.zip(now) { a, b -> abs(a - b) }.max()
                assertTrue(largest < 0.02, "shift $shift moves the estimate by $largest")
            }
        }
    }

    @Test
    fun `with the opener on seat 0 the estimate is the one of a plain game`() {
        val game = games().first()
        assertEquals(0, game.openingSeat)
        assertEquals(EstimateTimeline(PartnerEstimator(fast)).update(game), EstimateTimeline(PartnerEstimator(fast), canonicalSeats = true).update(game))
    }

    @Test
    fun `correcting who led the first trick moves the anchor`() {
        val record = GameRecord(Game.start(setup(caller = 1, opener = 3, me = 0))).play(card("5D"))
        assertEquals(false, record.hasCorrections)
        val corrected = record.correctPlayer(0, 4).play(card("7D"))
        assertTrue(corrected.hasCorrections)
        assertEquals(4, corrected.game.openingSeat)
        assertEquals(2, corrected.game.canonical().setup.caller)
        // As if the right player had led from the start, in the estimates before the first card too.
        val right = Game.start(setup(caller = 1, opener = 4, me = 0)).playAll("5D 7D")
        val timeline = EstimateTimeline(PartnerEstimator(fast), canonicalSeats = true)
        timeline.update(record.game)
        assertEquals(EstimateTimeline(PartnerEstimator(fast), canonicalSeats = true).update(right), timeline.update(corrected.game))
    }

    @Test
    fun `undoing leaves a mark, even if nothing is left of it`() {
        val start = GameRecord(Game.start(setup()))
        assertEquals(start, start.undo())
        val undone = start.play(card("5D")).undo()
        assertEquals(start.game, undone.game)
        assertTrue(undone.hasCorrections)
        assertNotEquals(start, undone)
    }

    @Test
    fun `a record survives saving, and games of older versions are told apart`() {
        val record = GameRecord(Game.start(setup(me = 1).copy(iDontHaveCalledCard = true))).play(card("5D"))
        for (state in listOf(record, record.undo(), record.admitCalledCard(), record.copy(isTest = true, id = "a-b", startedAtEpochSec = 7, millis = listOf(0.5, 1e-3)))) {
            assertEquals(state, GameCodec.decodeRecord(GameCodec.encodeRecord(state)))
        }
        val older = GameCodec.decodeRecord(GameCodec.encode(record.game))
        assertEquals(GameRecord(record.game, canonicalSeats = false), older)
        assertTrue(GameCodec.decodeRecord(GameCodec.encode(record.game.correctPlayer(0, 2))).hasCorrections)
    }
}
