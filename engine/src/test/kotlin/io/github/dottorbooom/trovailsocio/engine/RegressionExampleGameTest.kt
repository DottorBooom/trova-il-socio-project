package io.github.dottorbooom.trovailsocio.engine

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A fixed example game and the numbers the estimate gives for it today. They are a baseline, not
 * a statement that they are right: a deliberate change to the model is expected to update them.
 */
class RegressionExampleGameTest {
    // Clockwise around the table; with the default counterclockwise play the order is
    // Io, Bruno, Carla, Dario, Elena.
    private val names = listOf("Io", "Elena", "Dario", "Carla", "Bruno")
    private val elena = 1
    private val dario = 2
    private val carla = 3
    private val bruno = 4

    private val myHand = cards("3D 6D 2D JC KS 7S 5B HB").toSet()

    /** Bruno called the ace of coppe, Carla leads, and Dario holds the called card. */
    private val plays = cards(
        "5D 7D JD 2D 4D " +
            "6S 7S 5C 4B AD " +
            "6B JB KB AB 5B " +
            "JS KS 7C 2C 4S " +
            "2S 3S AC",
    )

    private fun setup(me: Int? = 0, hand: Set<Card>? = myHand) =
        GameSetup(names, caller = bruno, Rank.ACE, Suit.COPPE, opener = carla, me = me, myHand = hand)

    /** The game before any play, then after each of them. */
    private fun moments(setup: GameSetup) = plays.runningFold(Game.start(setup)) { game, card -> game.play(card) }

    private fun assertPercentages(expected: String, estimates: List<PartnerEstimate>) {
        val rows = expected.trim().lines().map { line -> line.trim().split(Regex(" +")).map(String::toDouble) }
        assertEquals(rows.size, estimates.size)
        rows.zip(estimates).forEachIndexed { index, (row, estimate) ->
            val actual = listOf(elena, dario, carla, bruno).map { 100 * estimate.holderProbabilities[it] }
            assertTrue(
                row.zip(actual).all { (a, b) -> abs(a - b) <= 0.051 },
                "After $index plays: expected $row, got ${actual.map { "%.1f".format(it) }}",
            )
        }
    }

    @Test
    fun `the tricks go as described`() {
        val tricks = moments(setup()).last().completedTricks
        assertEquals(listOf(elena, bruno, elena, bruno), tricks.map { it.winner })
        assertEquals(listOf(2, 11, 17, 6), tricks.map { it.points })
    }

    // Columns: Elena, Dario, Carla, Bruno alone. One row before any play, then one after each.
    @Test
    fun `baseline with my hand entered`() {
        val estimator = PartnerEstimator()
        assertPercentages(
            """
            31.7 31.7 31.7 5.0
            32.1 32.1 30.8 5.1
            31.6 33.0 30.4 5.0
            33.4 32.3 29.5 4.9
            33.5 32.3 29.4 4.9
            33.2 32.3 29.6 4.9
            31.9 32.9 30.3 4.9
            31.9 33.0 30.1 5.0
            31.6 32.7 30.0 5.7
            33.3 34.1 26.7 5.9
            14.4 71.4 11.6 2.6
            15.0 71.3 11.9 1.8
            15.5 72.8 9.9 1.8
            16.6 71.1 10.4 1.9
            11.7 75.8 10.5 2.0
            11.7 75.7 10.6 2.0
            9.5 77.5 10.9 2.0
            9.6 77.5 10.9 2.0
            9.4 78.3 10.6 1.7
            9.6 79.6 9.1 1.7
            12.6 73.2 12.0 2.2
            13.2 73.2 12.5 1.2
            13.0 81.0 4.8 1.1
            0.0 100.0 0.0 0.0
            """,
            moments(setup()).map(estimator::estimate),
        )
    }

    @Test
    fun `baseline for an observer`() {
        val estimator = PartnerEstimator()
        assertPercentages(
            """
            23.8 23.8 23.8 5.0
            23.9 23.9 23.2 5.1
            23.6 24.9 22.8 5.0
            25.3 24.4 22.5 4.8
            26.5 25.5 23.4 5.1
            26.3 25.7 23.6 5.1
            25.3 25.9 24.1 5.2
            25.1 25.7 23.8 5.1
            24.9 25.4 23.6 5.9
            26.1 26.3 20.8 6.2
            12.8 63.2 10.4 3.0
            13.2 63.2 10.5 2.2
            13.8 64.1 8.7 2.2
            14.4 62.5 9.1 2.3
            10.3 66.0 9.3 2.4
            11.5 72.4 10.4 2.7
            9.6 73.9 10.8 2.7
            9.5 73.8 10.8 2.7
            9.3 74.5 10.6 2.2
            9.3 75.8 8.7 2.3
            12.4 68.4 11.4 2.9
            13.2 68.0 12.1 1.7
            13.0 75.7 4.6 1.6
            0.0 100.0 0.0 0.0
            """,
            moments(setup(me = null, hand = null)).map(estimator::estimate),
        )
    }

    @Test
    fun `naming my seat without my hand changes nothing`() {
        val named = moments(setup(me = 0, hand = null))
        val observer = moments(setup(me = null, hand = null))
        val first = PartnerEstimator()
        val second = PartnerEstimator()
        named.zip(observer).forEach { (a, b) -> assertEquals(second.estimate(b), first.estimate(a)) }
    }

    @Test
    fun `an estimate does not depend on how the earlier ones were computed`() {
        // Right before the called card shows up, when everything still has to be estimated.
        val games = moments(setup()).dropLast(1)
        val stepByStep = PartnerEstimator()
        val estimates = games.map(stepByStep::estimate)
        assertEquals(estimates.last(), PartnerEstimator().estimate(games.last()))
    }

    private val calledCard = card("AC").index
    private val policy = PlayPolicy(EstimatorConfig.DEFAULT.policy, Suit.COPPE, calledCard, bruno)

    private fun mask(cards: List<Card>) = cards.fold(0L) { all, card -> all or bit(card.index) }

    private fun chances(context: PlayContext, hand: String, role: Role) =
        cards(hand).associateWith { policy.probability(context, mask(cards(hand)), role.ordinal, it.index) }

    /** Dario closes the second trick, which Bruno is winning. */
    @Test
    fun `baseline for the choice of the tenth card`() {
        val before = moments(setup(me = null, hand = null))[9]
        val publicSamples = EstimatorConfig.DEFAULT.publicSamples
        val belief = PartnerEstimator(EstimatorConfig.DEFAULT.copy(shownSamples = publicSamples)).estimate(before)
        val context = policy.context(
            player = dario,
            trick = checkNotNull(before.currentTrick).plays,
            trickIndex = 1,
            played = mask(before.plays.map { it.card }),
            belief = belief.holderProbabilities.toDoubleArray(),
        )
        val hand = "AD 4S 5S 2B KB 4C AC"

        fun percentOf(card: String, role: Role) = 100 * chances(context, hand, role).getValue(card(card))

        assertEquals(3.0, percentOf("AD", Role.DEFENDER), 0.051)
        assertEquals(38.1, percentOf("AD", Role.OPEN_PARTNER), 0.051)
        assertEquals(7.0, percentOf("AD", Role.COVERT_PARTNER), 0.051)
        // Low trumps are not thrown away for nothing.
        assertEquals(4.8, percentOf("4C", Role.DEFENDER), 0.051)
    }
}
