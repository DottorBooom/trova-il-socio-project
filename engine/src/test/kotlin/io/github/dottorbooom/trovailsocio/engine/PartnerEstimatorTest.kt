package io.github.dottorbooom.trovailsocio.engine

import kotlin.math.exp
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PartnerEstimatorTest {
    private val fast = EstimatorConfig.DEFAULT.copy(shownSamples = 500, publicSamples = 250, minEffectiveSamples = 50)
    private val handWithout = cards("AD 3D KD HD JD 7D 6D 5D").toSet()

    private fun assertProbabilities(expected: List<Double>, actual: PartnerEstimate) {
        expected.zip(actual.holderProbabilities).forEach { (e, a) -> assertEquals(e, a, 1e-9) }
    }

    @Test
    fun `before any play only the prior counts`() {
        val estimate = PartnerEstimator().estimate(Game.start(setup()))
        assertProbabilities(listOf(0.05, 0.2375, 0.2375, 0.2375, 0.2375), estimate)
        assertEquals(0.05, estimate.callerAloneProbability, 1e-9)
    }

    @Test
    fun `I am ruled out when my hand does not have the called card`() {
        val estimate = PartnerEstimator().estimate(Game.start(setup(me = 1, myHand = handWithout)))
        assertProbabilities(listOf(0.05, 0.0, 0.95 / 3, 0.95 / 3, 0.95 / 3), estimate)
    }

    @Test
    fun `I am the partner for sure when my hand has the called card`() {
        val hand = cards("3C 3D KD HD JD 7D 6D 5D").toSet()
        assertProbabilities(listOf(0.0, 1.0, 0.0, 0.0, 0.0), PartnerEstimator().estimate(Game.start(setup(me = 1, myHand = hand))))
    }

    @Test
    fun `ruling myself out leaves the chance of a caller playing alone as it was`() {
        val ruledOut = PartnerEstimator().estimate(Game.start(setup(me = 1).copy(iDontHaveCalledCard = true)))
        assertProbabilities(listOf(0.05, 0.0, 0.95 / 3, 0.95 / 3, 0.95 / 3), ruledOut)
        val caller = PartnerEstimator().estimate(Game.start(setup(me = 0).copy(iDontHaveCalledCard = true)))
        assertProbabilities(listOf(0.0, 0.25, 0.25, 0.25, 0.25), caller)
    }

    @Test
    fun `ruling myself out is private, others judge the plays as before`() {
        repeat(6) { seed ->
            val random = Random(seed)
            val hands = deal(random)
            val holder = hands.indexOfFirst { card("3C") in it }
            // From the caller's seat too, when it is not the holder.
            val me = if (seed % 2 == 0 && holder != 0) 0 else (holder + 1) % PLAYER_COUNT
            val end = playOut(Game.start(setup(me = me)), hands, Suit.COPPE, random)
                .last { it.partnerKnowledge.holder == null && it.plays.size <= 20 }
            val ruledOut = Game.restore(end.setup.copy(iDontHaveCalledCard = true), end.events)
            val off = PartnerEstimator(fast)
            val on = PartnerEstimator(fast)
            val shownOff = off.estimate(end)
            val shownOn = on.estimate(ruledOut)
            assertEquals(end.plays.size, off.publicBeliefs().size)
            assertEquals(off.publicBeliefs(), on.publicBeliefs())
            assertTrue(on.publicBeliefs().drop(1).any { it != null && it[me] > 0.0 })
            assertEquals(0.0, shownOn.holderProbabilities[me])
            assertTrue(shownOff.holderProbabilities[me] > 0.0)
            // Switching on the same instance changes nothing either.
            assertEquals(shownOn, off.estimate(ruledOut))
            assertEquals(shownOff, on.estimate(end))
        }
    }

    @Test
    fun `the estimate says how many deals it took`() {
        val start = Game.start(setup())
        assertNull(PartnerEstimator(fast).estimate(start).samples)
        val game = start.playAll("4D KD 5S 6S 7S")
        assertEquals(fast.shownSamples, PartnerEstimator(fast.copy(minEffectiveSamples = 1)).estimate(game).samples)
        // Never enough: doubled up to the limit.
        val greedy = fast.copy(minEffectiveSamples = 1_000_000, maxSampleFactor = 4)
        assertEquals(4 * fast.shownSamples, PartnerEstimator(greedy).estimate(game).samples)
        assertNull(PartnerEstimator(fast).estimate(start.playAll("3C")).samples)
    }

    @Test
    fun `playing the called card gives certainty`() {
        val game = Game.start(setup()).playAll("4D KD 3C")
        assertProbabilities(listOf(0.0, 0.0, 1.0, 0.0, 0.0), PartnerEstimator(fast).estimate(game))
        assertProbabilities(listOf(1.0, 0.0, 0.0, 0.0, 0.0), PartnerEstimator(fast).estimate(Game.start(setup()).playAll("3C")))
    }

    @Test
    fun `probabilities always add up to one, from every point of view`() {
        repeat(12) { seed ->
            val random = Random(seed)
            val hands = deal(random)
            val me = seed % PLAYER_COUNT
            val start = Game.start(
                when (seed % 4) {
                    0 -> setup()
                    1 -> setup(me = me, myHand = hands[me])
                    2 -> blindSetup()
                    else -> blindSetup(me = me, myHand = hands[me])
                },
            )
            val estimator = PartnerEstimator(fast)
            for (state in playOut(start, hands, Suit.COPPE, random)) {
                val estimate = estimator.estimate(state)
                val possible = state.partnerKnowledge.possibleHolders
                assertEquals(1.0, estimate.holderProbabilities.sum(), 1e-9)
                estimate.holderProbabilities.forEachIndexed { seat, p -> assertEquals(seat in possible, p > 0, "$seat $possible $p") }
            }
        }
    }

    /** Player 2 gives an ace away twice, both times while the caller is winning. */
    private val twoLoadsForCaller = Game.start(setup(opener = 3)).playAll("2D 4D KD 5D AS").playAll("HC 2S AB 4S 5S")

    @Test
    fun `loading the caller twice makes a player stand out`() {
        val probabilities = PartnerEstimator().estimate(twoLoadsForCaller).holderProbabilities
        listOf(1, 3, 4).forEach { assertTrue(probabilities[2] > 3 * probabilities[it], "$probabilities") }
        assertTrue(probabilities[2] > 0.6, "$probabilities")
    }

    @Test
    fun `loading an opponent of the caller lowers the suspicion`() {
        // Player 3 wins while the caller has already played; player 2, the last one, gives an ace.
        val game = Game.start(setup(opener = 3)).playAll("KD 4D 2D 5D AS")
        val probabilities = PartnerEstimator().estimate(game).holderProbabilities
        listOf(1, 3, 4).forEach { assertTrue(probabilities[2] < probabilities[it], "$probabilities") }
    }

    @Test
    fun `random plays say nothing beyond how many cards are left`() {
        val config = fast.copy(callerSuitTilt = 0.0, policy = fast.policy.copy(epsilon = 1.0))
        val game = twoLoadsForCaller.playAll("6S 7S")
        // Seats 0 and 1 have five cards left, the others six.
        val weights = listOf(0.05 * 5, 0.2375 * 5, 0.2375 * 6, 0.2375 * 6, 0.2375 * 6)
        assertProbabilities(weights.map { it / weights.sum() }, PartnerEstimator(config).estimate(game))
    }

    /** Derived the other way round: the chance of the cards seen, for every trump count the caller may have started with. */
    @Test
    fun `with random plays the caller's long suit weighs as much as it should`() {
        val config = fast.copy(policy = fast.policy.copy(epsilon = 1.0))
        val game = twoLoadsForCaller.playAll("6S 7S")
        val shown = List(PLAYER_COUNT) { seat -> game.plays.filter { it.player == seat }.map { it.card } }
        val (callerTrumps, callerPlain) = shown[0].partition { it.suit == Suit.COPPE }.toList().map { it.size }
        assertTrue(callerTrumps > 0 && callerPlain > 0)

        /** The chance that a group of [size] cards out of [total] has [wanted] given ones. */
        fun has(wanted: Int, size: Int, total: Int) = (0 until wanted).fold(1.0) { p, i -> p * maxOf(size - i, 0) / (total - i) }

        val weights = (0 until PLAYER_COUNT).map { holder ->
            // Nine trumps and thirty other cards are dealt besides the called one.
            val sizes = List(PLAYER_COUNT) { if (it == holder) HAND_SIZE - 1 else HAND_SIZE }
            val counts = 0..minOf(9, sizes[0])
            fun ways(trumps: Int) = 1 / has(trumps, trumps, 9) / has(sizes[0] - trumps, sizes[0] - trumps, 30)
            val chances = counts.map { ways(it) * exp(config.callerSuitTilt * it) }.let { all -> all.map { it / all.sum() } }
            val likelihood = counts.sumOf { trumps ->
                val plain = sizes[0] - trumps
                val othersTrumps = shown.drop(1).flatten().count { it.suit == Suit.COPPE }
                val othersPlain = shown.drop(1).flatten().size - othersTrumps
                // The caller has these cards and not those of the others, who got them in the right seats.
                chances[trumps] * has(callerTrumps, trumps, 9) * has(callerPlain, plain, 30) *
                    has(othersTrumps, 9 - trumps, 9 - callerTrumps) * has(othersPlain, 30 - plain, 30 - callerPlain)
            }
            var left = 39 - sizes[0]
            val seats = (1 until PLAYER_COUNT).fold(1.0) { p, seat ->
                shown[seat].indices.fold(p) { q, i -> q * (sizes[seat] - i) / left-- }
            }
            // Random plays: only the size of the hands matters, the same for all the hypotheses.
            (if (holder == 0) 0.05 else 0.2375) * likelihood * seats
        }
        assertProbabilities(weights.map { it / weights.sum() }, PartnerEstimator(config).estimate(game))
    }

    @Test
    fun `results depend only on the seed, also after undoing and correcting`() {
        val reused = PartnerEstimator(fast, seed = 7)
        val last = playOut(Game.start(setup()), deal(Random(5)), Suit.COPPE, Random(5))
            .last { it.partnerKnowledge.holder == null }
        reused.estimate(last)
        val corrected = twoLoadsForCaller.correctPlayer(9, player = 4)
        for (game in listOf(twoLoadsForCaller, twoLoadsForCaller.undo().undo(), corrected, last)) {
            assertEquals(PartnerEstimator(fast, seed = 7).estimate(game), reused.estimate(game))
        }
    }

    @Test
    fun `different seeds give close results`() {
        val first = PartnerEstimator(seed = 1).estimate(twoLoadsForCaller)
        val second = PartnerEstimator(seed = 2).estimate(twoLoadsForCaller)
        first.holderProbabilities.zip(second.holderProbabilities).forEach { (a, b) -> assertEquals(a, b, 0.04) }
        assertTrue(assertNotNull(first.effectiveSamples) >= EstimatorConfig.DEFAULT.minEffectiveSamples)
    }

    @Test
    fun `a blind trick is not used as evidence`() {
        val blind = Game.start(blindSetup()).playAll("4D AD 5S 3D 7S")
        val expected = listOf(0.05, 0.2375, 0.2375, 0.2375, 0.2375)
        assertProbabilities(expected, PartnerEstimator(fast).estimate(blind))
        assertProbabilities(expected, PartnerEstimator(fast).estimate(blind.declareSuit(Suit.SPADE)))
    }

    @Test
    fun `before the declaration holding a two makes me a candidate`() {
        val hand = cards("2D 3D KD HD JD 7D 6D 5D").toSet()
        val with = PartnerEstimator(fast).estimate(Game.start(blindSetup(me = 1, myHand = hand)))
        assertTrue(with.holderProbabilities[1] in 0.2..0.3, "$with")
        val without = PartnerEstimator(fast).estimate(Game.start(blindSetup(me = 1, myHand = handWithout)))
        assertEquals(0.0, without.holderProbabilities[1])
    }

    @Test
    fun `a configuration with a missing setting is rejected`() {
        assertFailsWith<IllegalArgumentException> { EstimatorConfig.load("prior.callerAlone=0.05".reader()) }
    }
}
