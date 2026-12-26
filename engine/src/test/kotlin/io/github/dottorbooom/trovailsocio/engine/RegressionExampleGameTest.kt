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
            34.0 34.0 26.7 5.4
            35.2 31.8 27.5 5.6
            35.3 31.8 27.3 5.6
            35.2 31.9 27.4 5.6
            35.2 31.9 27.6 5.2
            28.8 35.2 30.3 5.7
            28.8 35.1 30.3 5.8
            28.9 35.4 30.5 5.2
            29.9 37.0 27.7 5.4
            11.7 75.3 10.9 2.1
            12.1 76.0 11.1 0.9
            12.6 79.3 7.1 0.9
            17.9 70.7 10.2 1.3
            9.7 78.3 10.6 1.4
            9.8 78.1 10.7 1.4
            5.7 81.5 11.4 1.5
            5.7 81.5 11.4 1.5
            5.8 82.4 11.2 0.6
            6.0 83.8 9.6 0.7
            5.5 84.1 9.8 0.7
            5.3 84.2 10.2 0.2
            5.1 92.7 2.0 0.2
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
            24.9 24.9 19.9 5.3
            25.4 23.4 20.3 5.4
            25.6 23.4 20.2 5.3
            27.4 24.7 21.6 5.7
            27.3 25.1 21.8 5.4
            22.0 26.7 23.4 5.8
            22.5 27.5 23.9 6.0
            22.8 27.6 23.9 5.4
            23.7 28.5 21.4 5.6
            10.7 67.2 9.8 2.5
            10.9 68.0 10.0 1.1
            11.5 70.5 6.4 1.1
            15.4 60.5 8.6 1.5
            8.4 65.7 9.1 1.6
            9.8 76.0 10.7 1.9
            5.7 79.4 11.3 1.9
            5.7 79.8 11.3 1.9
            5.7 80.7 11.4 0.8
            5.8 82.6 9.3 0.9
            5.8 82.1 9.9 0.9
            5.9 82.2 10.3 0.2
            5.8 90.7 2.0 0.2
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
        assertEquals(35.5, percentOf("AD", Role.OPEN_PARTNER), 0.051)
        assertEquals(6.3, percentOf("AD", Role.COVERT_PARTNER), 0.051)
        assertEquals(12.7, percentOf("4C", Role.DEFENDER), 0.051)
    }

    /** A known weakness: leading the called ace at once is judged likelier than leading low. */
    @Test
    fun `baseline for an open partner leading the first card`() {
        val prior = doubleArrayOf(0.2375, 0.2375, 0.2375, 0.2375, 0.05)
        val context = policy.context(dario, trick = emptyList(), trickIndex = 0, played = 0L, belief = prior)
        val chances = chances(context, "AC 4C AD 7D 5S 4S KB 2B", Role.OPEN_PARTNER)

        assertTrue(chances.getValue(card("AC")) > chances.getValue(card("2B")))
    }
}
