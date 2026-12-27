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
            32.5 32.5 29.9 5.1
            32.2 32.9 29.9 5.0
            33.7 32.2 29.2 4.9
            33.8 32.2 29.1 4.9
            33.8 32.3 29.2 4.7
            31.5 33.4 30.3 4.8
            31.4 33.5 30.2 4.8
            31.5 33.3 30.3 4.9
            33.1 34.8 27.2 5.0
            13.7 72.9 11.4 2.0
            14.1 72.9 11.8 1.1
            14.5 75.2 9.1 1.1
            16.7 71.6 10.4 1.3
            10.7 77.4 10.5 1.4
            10.9 77.2 10.6 1.4
            8.1 79.6 10.9 1.4
            8.1 79.6 10.9 1.4
            8.2 79.9 10.9 0.9
            8.2 82.0 8.9 0.9
            10.0 77.4 11.4 1.1
            10.4 77.4 11.7 0.5
            10.1 85.8 3.6 0.4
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
            24.2 24.2 22.4 5.1
            24.0 24.5 22.4 5.0
            25.4 24.1 22.0 4.9
            26.6 25.3 23.1 5.2
            26.7 25.5 23.5 4.9
            25.0 26.3 23.8 5.1
            24.7 26.1 24.0 5.0
            24.7 26.1 23.8 5.1
            25.6 27.1 21.3 5.2
            12.2 64.9 10.2 2.5
            12.5 65.0 10.5 1.4
            12.9 66.6 8.2 1.4
            14.5 62.7 9.0 1.6
            9.4 66.9 9.3 1.6
            10.8 74.5 10.5 1.9
            8.2 76.5 11.0 1.9
            8.1 76.8 11.0 1.9
            8.2 77.2 11.0 1.3
            8.3 78.8 8.9 1.3
            10.0 74.6 10.9 1.5
            10.5 74.3 11.5 0.6
            10.5 82.3 3.5 0.6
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
        assertEquals(36.7, percentOf("AD", Role.OPEN_PARTNER), 0.051)
        assertEquals(6.6, percentOf("AD", Role.COVERT_PARTNER), 0.051)
        // A low trump is given up less often than a low card of another suit (23.2% each).
        assertEquals(10.1, percentOf("4C", Role.DEFENDER), 0.051)
    }
}
