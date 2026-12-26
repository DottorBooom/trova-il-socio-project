package io.github.dottorbooom.trovailsocio.engine.simulation

import kotlin.math.ln
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class EvaluationMetricsTest {
    private val once: (Forecast) -> Int = { 1 }

    /** The caller is seat 0, so the first chance is that of a caller playing alone. */
    private fun forecast(game: Int, holder: Int, vararg chances: Double) = Forecast(game, 1, 0, holder, chances.toList(), null)

    private val right = forecast(1, 1, 0.1, 0.6, 0.3, 0.0, 0.0)
    private val wrong = forecast(2, 2, 0.1, 0.6, 0.3, 0.0, 0.0)
    private val alone = forecast(3, 0, 0.2, 0.5, 0.3, 0.0, 0.0)

    @Test
    fun `scores of known forecasts`() {
        assertEquals(-(ln(0.6) + ln(0.3)) / 2, LOG_LOSS(listOf(right, wrong), once), 1e-12)
        assertEquals(0.01 + 0.16 + 0.09, BRIER(listOf(right), once), 1e-12)
        // Games with the caller alone have no partner to find.
        assertEquals(0.5, TOP_1(listOf(right, wrong, alone), once), 1e-12)
        assertEquals(0.4 / 3, MEAN_ALONE(listOf(right, wrong, alone), once), 1e-12)
        assertEquals((0.01 + 0.01 + 0.64) / 3, BRIER_ALONE(listOf(right, wrong, alone), once), 1e-12)
    }

    @Test
    fun `the loss splits into who the partner is and whether there is one`() {
        // Without the caller the chances of 0.6 and 0.3 become 2/3 and 1/3. The lone caller does not count.
        assertEquals(-(ln(2 / 3.0) + ln(1 / 3.0)) / 2, LOG_LOSS_PARTNER(listOf(right, wrong, alone), once), 1e-12)
        assertEquals(-(2 * ln(0.9) + ln(0.2)) / 3, LOG_LOSS_ALONE(listOf(right, wrong, alone), once), 1e-12)
        val all = listOf(right, wrong, alone)
        assertEquals(LOG_LOSS(all, once), LOG_LOSS_ALONE(all, once) + LOG_LOSS_PARTNER(all, once) * 2 / 3, 1e-12)
    }

    @Test
    fun `weights count as repetitions`() {
        for (metric in listOf(LOG_LOSS, LOG_LOSS_PARTNER, LOG_LOSS_ALONE, BRIER, TOP_1, BRIER_ALONE, AUC_ALONE, calibrationError(EVERY_PLAYER))) {
            val weighted = metric(listOf(right, wrong, alone)) { if (it === wrong) 3 else 1 }
            assertEquals(metric(listOf(right, wrong, wrong, wrong, alone), once), weighted, 1e-12)
        }
    }

    @Test
    fun `calibration compares what is stated with what is true`() {
        assertEquals(0.1, calibrationError(FAVOURITE)(listOf(right, wrong), once), 1e-12)
        val table = reliability(listOf(right, wrong), EVERY_PLAYER)
        assertEquals(listOf(1, 3, 6), table.indices.filter { table[it] != null })
        assertEquals(0.5, table[6]!!.actual, 1e-12)
        assertEquals(0.6, table[6]!!.stated, 1e-12)
    }

    @Test
    fun `the area under the curve is the chance of ranking a pair right`() {
        fun given(isAlone: Boolean, chance: Double) = forecast(0, if (isAlone) 0 else 1, chance, 1 - chance, 0.0, 0.0, 0.0)
        assertEquals(1.0, AUC_ALONE(listOf(given(true, 0.3), given(false, 0.2), given(false, 0.1)), once))
        assertEquals(0.0, AUC_ALONE(listOf(given(true, 0.1), given(false, 0.2)), once))
        assertEquals(0.5, AUC_ALONE(listOf(given(true, 0.2), given(false, 0.2)), once))
        val mixed = listOf(given(true, 0.3), given(true, 0.1), given(false, 0.2), given(false, 0.1))
        assertEquals((2 + 0.5) / 4, AUC_ALONE(mixed, once), 1e-12)
    }

    @Test
    fun `intervals resample whole games, on the same ones for both versions`() {
        val many = List(400) { game -> if (game % 4 == 0) forecast(game, 2, 0.1, 0.6, 0.3, 0.0, 0.0) else forecast(game, 1, 0.1, 0.6, 0.3, 0.0, 0.0) }
        val top = interval(many, TOP_1)
        assertEquals(0.75, top.value, 1e-12)
        // Two standard errors of a proportion over 400 games are about 0.042.
        assertEquals(0.708, top.low, 0.01)
        assertEquals(0.792, top.high, 0.01)
        val same = interval(many, TOP_1, reference = many)
        assertTrue(same.low == 0.0 && same.high == 0.0)
        assertFailsWith<IllegalArgumentException> { interval(many, TOP_1, reference = many.drop(1)) }
    }
}
