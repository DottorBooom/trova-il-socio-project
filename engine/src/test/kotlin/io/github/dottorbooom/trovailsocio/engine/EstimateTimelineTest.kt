package io.github.dottorbooom.trovailsocio.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EstimateTimelineTest {
    @Test
    fun `an estimate keeps the time it took when it was worked out`() {
        val timeline = EstimateTimeline(PartnerEstimator(EstimatorConfig.DEFAULT.copy(shownSamples = 250, publicSamples = 250)))
        val game = Game.start(setup()).playAll("4D KD 5S")
        val first = timeline.updateTimed(game)
        val second = timeline.updateTimed(game.play(card("6S")))
        assertEquals(4, first.size)
        assertTrue(first.all { it.millis > 0 })
        assertEquals(first, second.take(4))
        assertEquals(first.map { it.estimate }, timeline.update(game))
    }

    private val config = EstimatorConfig.DEFAULT.copy(shownSamples = 500, publicSamples = 250, minEffectiveSamples = 50)
    private val game = Game.start(setup(opener = 3)).playAll("2D 4D KD 5D AS").playAll("HC 2S AB 4S 5S")

    @Test
    fun `there is one estimate for each moment and the last is the current one`() {
        val timeline = EstimateTimeline(PartnerEstimator(config)).update(game)
        assertEquals(11, timeline.size)
        assertEquals(PartnerEstimator(config).estimate(game), timeline.last())
    }

    @Test
    fun `a reused timeline matches a new one after undoing, correcting and declaring`() {
        val reused = EstimateTimeline(PartnerEstimator(config))
        val blind = Game.start(blindSetup()).playAll("4D AD 5S 3D 7S")
        for (state in listOf(game, game.undo(), game.correctPlayer(9, 4), blind, blind.declareSuit(Suit.SPADE).playAll("6S"))) {
            assertEquals(EstimateTimeline(PartnerEstimator(config)).update(state), reused.update(state))
        }
    }

    @Test
    fun `the loads given to the caller explain the suspicion`() {
        val timeline = EstimateTimeline(PartnerEstimator(config)).update(game)
        val shifts = game.biggestShifts(timeline, seat = 2, limit = 2)
        assertEquals(setOf(card("AS"), card("AB")), shifts.map { it.play.card }.toSet())
        shifts.forEach {
            assertEquals(PlayEffect.LEAVES_TO_CALLER, it.effect)
            assertTrue(it.delta > 0.05)
        }
        assertEquals(listOf(true), shifts.filter { it.play.card == card("AS") }.map { it.isLastToPlay })
    }

    @Test
    fun `effects describe what happened to the trick`() {
        val timeline = List(11) { step -> PartnerEstimate(0, List(5) { step.toDouble() }, null) }
        val effects = game.biggestShifts(timeline, seat = 1, limit = 10).associate { it.play.card to it.effect }
        assertEquals(PlayEffect.LEADS, effects[card("2D")])
        assertEquals(PlayEffect.TAKES_FROM_OTHER, effects[card("KD")])
        assertEquals(PlayEffect.LEAVES_TO_CALLER, effects[card("5D")])
        val takes = Game.start(setup()).playAll("4D KD 2S")
        val effectsAfterTake = takes.biggestShifts(timeline, seat = 1, limit = 10).associate { it.play.card to it.effect }
        assertEquals(PlayEffect.TAKES_FROM_CALLER, effectsAfterTake[card("KD")])
        assertEquals(PlayEffect.LEAVES_TO_OTHER, effectsAfterTake[card("2S")])
    }
}
