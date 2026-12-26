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
            31.4 31.5 32.1 5.0
            30.8 32.7 31.5 4.9
            32.3 32.2 30.8 4.7
            32.4 32.2 30.7 4.7
            32.2 32.2 30.9 4.8
            32.3 32.0 31.0 4.7
            32.3 32.1 30.8 4.8
            31.8 31.5 30.4 6.3
            33.5 32.9 27.2 6.5
            14.7 70.3 12.1 2.9
            15.2 69.8 12.3 2.7
            15.6 70.8 10.9 2.7
            14.9 72.3 10.2 2.6
            10.5 76.7 10.2 2.6
            10.5 76.6 10.3 2.6
            9.2 77.6 10.5 2.7
            9.3 77.6 10.5 2.7
            9.1 77.9 10.1 2.9
            9.1 78.9 9.1 2.9
            12.0 72.1 12.1 3.8
            12.7 71.8 12.7 2.9
            12.4 79.2 5.7 2.7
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
            23.6 23.6 24.2 5.0
            23.2 24.9 23.8 4.9
            24.6 24.4 23.5 4.8
            26.0 25.7 24.6 5.1
            25.8 25.9 24.8 5.1
            26.0 25.6 24.9 5.1
            25.7 25.3 24.5 5.0
            25.3 24.8 24.1 6.7
            26.4 25.7 21.4 6.9
            13.1 62.5 10.8 3.4
            13.4 62.1 10.9 3.2
            13.9 62.6 9.6 3.3
            13.2 64.7 9.0 3.1
            9.4 68.1 9.0 3.2
            10.4 73.4 10.1 3.5
            9.3 74.2 10.4 3.6
            9.2 74.0 10.4 3.6
            9.0 74.2 10.1 3.7
            8.9 75.1 8.8 3.9
            11.8 67.5 11.5 4.9
            12.7 66.8 12.3 3.9
            12.3 74.1 5.4 3.8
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
