package io.github.dottorbooom.trovailsocio.engine.simulation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DecisionTest {
    private val count = 1000

    /** Games in which seat 1, the favourite, is the partner in six out of ten; the caller is seat 0. */
    private fun games(favourite: Double, alone: Double = 0.05, isAlone: (Int) -> Boolean = { it % 20 == 7 }) = List(count) { game ->
        val holder = if (isAlone(game)) 0 else if (game % 10 < 6) 1 else 2
        val other = (1 - alone - favourite) / 3
        Forecast(game, 1, 0, holder, listOf(alone, favourite, other, other, other), null)
    }

    private fun decide(old: List<Forecast>, new: List<Forecast>, weakCalls: Set<Int> = (0 until count / 2).toSet(), balanced: Comparison? = null): Decision {
        val all = VIEWS.associateWith { Comparison(old, new) }
        return decide(all, balanced?.let { VIEWS.associateWith { _ -> it } } ?: all, weakCalls, rounds = 200)
    }

    private fun Decision.triggered() = vetoes.filter { it.isTriggered }.map { it.name.take(2) }.toSet()

    @Test
    fun `a clear improvement is a go`() {
        val decision = decide(games(0.40), games(0.55))
        assertTrue(decision.isGo)
        assertEquals(emptySet(), decision.triggered())
        assertEquals(decision.views.getValue("hand").value, decision.primary.value, 1e-12)
    }

    @Test
    fun `no difference, or a worse estimate, is a no-go`() {
        assertFalse(decide(games(0.55), games(0.55)).isGo)
        assertFalse(decide(games(0.55), games(0.40)).isBetter)
    }

    @Test
    fun `both points of view must agree`() {
        val better = Comparison(games(0.30), games(0.55))
        val worse = Comparison(games(0.57), games(0.55))
        val decision = decide(mapOf("observer" to better, "hand" to worse), mapOf("observer" to better, "hand" to worse), setOf(1, 2, 3), rounds = 200)
        assertTrue(decision.primary.high < 0)
        assertFalse(decision.isBetter)
    }

    @Test
    fun `overconfidence counts only the bins where too much is stated`() {
        // The favourite is right 60% of the times.
        assertEquals(0.0, OVERCONFIDENCE(games(0.45)) { 1 }, 1e-9)
        assertEquals(0.15, OVERCONFIDENCE(games(0.75)) { 1 }, 1e-9)
        assertEquals(0.075, OVERCONFIDENCE(games(0.45) + games(0.75)) { 1 }, 1e-9)
        // Above 90% it does not count.
        assertEquals(0.0, OVERCONFIDENCE(games(0.94)) { 1 }, 1e-9)
        assertEquals(setOf("V1", "V2", "V4"), decide(games(0.55), games(0.75)).triggered())
        // From much caution to a little is not a move towards overconfidence.
        assertEquals(emptySet(), decide(games(0.41), games(0.54)).triggered())
    }

    @Test
    fun `losses on weak calls block the release`() {
        val old = games(0.55)
        val new = games(0.05).take(100) + old.drop(100)
        assertTrue("V4" in decide(old, new, weakCalls = (0 until 100).toSet()).triggered())
        assertTrue("V4" !in decide(old, new, weakCalls = (100 until 1000).toSet()).triggered())
    }

    @Test
    fun `recognising callers who are alone matters, in order and in level`() {
        fun half(ifAlone: Double, ifNot: Double) = List(count) { game ->
            val chance = (if (game % 2 == 0) ifAlone else ifNot) + game % 7 * 0.01
            Forecast(game, 1, 0, if (game % 2 == 0) 0 else 1, listOf(chance, 1 - chance, 0.0, 0.0, 0.0), null)
        }
        val worse = Comparison(half(0.10, 0.05), half(0.05, 0.06))
        assertEquals(setOf("V3"), decide(games(0.40), games(0.55), balanced = worse).triggered())
        val same = Comparison(half(0.10, 0.05), half(0.10, 0.05))
        assertEquals(setOf("V5"), decide(games(0.40), games(0.55, alone = 0.09), balanced = same).triggered())
    }

    @Test
    fun `versions must have seen the same games`() {
        assertFailsWith<IllegalArgumentException> { Comparison(games(0.5), games(0.5).drop(1)) }
        assertFailsWith<IllegalArgumentException> { Comparison(games(0.5), games(0.5) { it % 20 == 8 }) }
    }
}
