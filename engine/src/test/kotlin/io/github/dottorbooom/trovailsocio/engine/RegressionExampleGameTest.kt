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
            32.6 32.6 29.6 5.1
            32.6 32.6 29.6 5.2
            34.0 32.1 28.9 5.1
            34.0 32.1 28.8 5.0
            33.8 32.1 29.1 4.9
            31.1 33.5 30.3 5.1
            31.1 33.5 30.2 5.2
            31.0 33.5 30.2 5.4
            32.3 34.9 27.3 5.5
            13.2 73.3 11.2 2.3
            13.6 73.6 11.4 1.4
            14.2 75.7 8.7 1.4
            16.6 71.5 10.2 1.6
            10.6 77.3 10.4 1.7
            10.6 77.1 10.5 1.7
            7.8 79.4 11.0 1.8
            7.8 79.4 11.0 1.8
            7.9 80.2 10.8 1.2
            8.1 81.4 9.3 1.2
            9.1 78.5 11.0 1.4
            9.3 78.6 11.5 0.6
            9.1 87.0 3.4 0.5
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
            24.2 24.2 22.2 5.1
            24.1 24.5 22.2 5.1
            25.4 24.1 21.8 5.0
            26.7 25.3 23.0 5.3
            26.6 25.5 23.1 5.2
            24.4 26.1 23.9 5.3
            24.4 26.2 23.9 5.3
            24.4 26.1 23.7 5.6
            25.4 26.9 21.2 5.8
            11.9 65.2 10.1 2.7
            12.2 65.5 10.2 1.7
            12.8 67.0 7.8 1.7
            14.4 62.7 8.9 1.9
            9.4 66.7 9.2 2.0
            10.6 74.7 10.5 2.3
            8.0 76.8 10.9 2.4
            7.9 76.9 10.9 2.3
            7.9 77.6 10.9 1.5
            8.0 79.1 9.1 1.6
            9.3 75.5 10.9 1.8
            9.7 75.5 11.5 0.8
            9.6 83.7 3.3 0.8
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

        assertEquals(2.8, percentOf("AD", Role.DEFENDER), 0.051)
        assertEquals(36.8, percentOf("AD", Role.OPEN_PARTNER), 0.051)
        assertEquals(6.6, percentOf("AD", Role.COVERT_PARTNER), 0.051)
        // A low trump is given up less often than a low card of another suit (23.3% each).
        assertEquals(10.1, percentOf("4C", Role.DEFENDER), 0.051)
    }
}
