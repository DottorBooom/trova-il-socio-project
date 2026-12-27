package io.github.dottorbooom.trovailsocio.engine.simulation

import io.github.dottorbooom.trovailsocio.engine.*
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

/** Time per card with the default settings, and how much the result changes with the seed. */
internal fun main() {
    val timesBySamples = sortedMapOf<Int, MutableList<Double>>()
    repeat(3) { round ->
        val millis = mutableListOf<Double>()
        val spreads = mutableListOf<Double>()
        val effective = mutableListOf<Double>()
        repeat(4) { gameSeed ->
            val random = Random(gameSeed)
            val hands = deal(random)
            val holder = (1..4).first { it != 1 }
            val called = hands[holder].first()
            val me = 1
            val setup = setup(calledRank = called.rank, calledSuit = called.suit, me = me, myHand = hands[me])
            val first = PartnerEstimator(seed = 1)
            val second = PartnerEstimator(seed = 2)
            var game = Game.start(setup)
            while (game.phase == GamePhase.PLAYING) {
                val hand = hands[game.currentPlayer!!] - game.plays.map { it.card }.toSet()
                game = game.play((hand - called).ifEmpty { hand }.random(random))
                val start = System.nanoTime()
                val a = first.estimate(game)
                millis += (System.nanoTime() - start) / 1e6
                // The first round is slower: the code is not compiled yet. Certain results take no time.
                a.samples?.takeIf { round > 0 }?.let { timesBySamples.getOrPut(it) { mutableListOf() } += millis.last() }
                val b = second.estimate(game)
                spreads += a.holderProbabilities.zip(b.holderProbabilities) { x, y -> abs(x - y) }.max()
                a.effectiveSamples?.let { effective += it }
            }
        }
        println(
            "round $round: per card avg %.0f ms, max %.0f ms; seed-to-seed difference avg %.3f, max %.3f; min effective samples %.0f"
                .format(millis.average(), millis.max(), spreads.average(), spreads.max(), effective.min()),
        )
    }
    println("Rounds 1 and 2, by N (the deals sampled for the hypothesis that needed the most):")
    for ((samples, times) in timesBySamples) {
        val sorted = times.sorted()
        fun percentile(share: Double) = sorted[((sorted.size - 1) * share).roundToInt()]
        println(
            "N = %d: %d estimates, median %.1f ms, 95th percentile %.1f ms, max %.1f ms"
                .format(samples, sorted.size, percentile(0.5), percentile(0.95), sorted.last()),
        )
    }
}
