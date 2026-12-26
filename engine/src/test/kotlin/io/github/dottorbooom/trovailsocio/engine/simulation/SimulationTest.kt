package io.github.dottorbooom.trovailsocio.engine.simulation

import io.github.dottorbooom.trovailsocio.engine.EstimatorConfig
import kotlin.test.Test
import kotlin.test.assertTrue

/** A quick guard against regressions; the real measurement is the "simulate" task. */
class SimulationTest {
    @Test
    fun `the estimate beats chance against the bots it was tuned with`() {
        val config = EstimatorConfig.DEFAULT.copy(shownSamples = 250, publicSamples = 250, minEffectiveSamples = 20)
        for (kind in listOf(BotKind.SCORING, BotKind.RULES)) {
            val secret = simulate(1..80, kind, config).filterNot { it.isCallerAlone }
                .flatMap { it.asObserver }.filter { it.isSecret && it.trick >= 3 }
            val rate = secret.count { it.isHit }.toDouble() / secret.size
            assertTrue(rate > 0.40, "$kind: $rate over ${secret.size} observations")
        }
    }
}
