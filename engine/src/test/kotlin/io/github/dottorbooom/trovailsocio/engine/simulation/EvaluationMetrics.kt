package io.github.dottorbooom.trovailsocio.engine.simulation

import java.util.SplittableRandom
import java.util.stream.IntStream
import kotlin.math.abs
import kotlin.math.ln

/** What an estimate said after a trick, reduced to what is needed to judge it. */
internal class Forecast(
    val game: Int,
    val trick: Int,
    val caller: Int,
    val holder: Int,
    val chances: List<Double>,
    val effectiveSamples: Double?,
) {
    val isSecret: Boolean get() = chances.max() < 1.0
    val isAlone: Boolean get() = holder == caller
    val loss: Double get() = -ln(chances[holder].coerceAtLeast(1e-6))
    val brier: Double get() = chances.withIndex().sumOf { (seat, p) -> (p - if (seat == holder) 1 else 0).let { it * it } }
    val isHit: Boolean get() = chances.indices.filter { it != caller }.maxBy { chances[it] } == holder
}

/** A number computed from forecasts, some of which may count more than once, or not at all. */
internal typealias Metric = (forecasts: List<Forecast>, weight: (Forecast) -> Int) -> Double

private fun mean(value: (Forecast) -> Double): Metric = { forecasts, weight ->
    var sum = 0.0
    var count = 0
    for (forecast in forecasts) {
        val times = weight(forecast)
        if (times == 0) continue
        sum += times * value(forecast)
        count += times
    }
    sum / count
}

internal val LOG_LOSS: Metric = mean { it.loss }

/**
 * The log loss on who the partner is, in games that have one, leaving out the chance of the caller
 * being alone. With [LOG_LOSS_ALONE] it splits [LOG_LOSS] into two separate questions.
 */
internal val LOG_LOSS_PARTNER: Metric = { forecasts, weight ->
    mean { -ln((it.chances[it.holder] / (1 - it.chances[it.caller])).coerceAtLeast(1e-6)) }(forecasts.filter { !it.isAlone }, weight)
}

/** The log loss on whether the caller is alone, all other players counting as one. */
internal val LOG_LOSS_ALONE: Metric = mean {
    val alone = it.chances[it.caller]
    -ln((if (it.isAlone) alone else 1 - alone).coerceAtLeast(1e-6))
}

/** The sum of squared errors over all the players. */
internal val BRIER: Metric = mean { it.brier }

/** How often the most likely partner is the real one, when there is a partner. */
internal val TOP_1: Metric = { forecasts, weight -> mean { if (it.isHit) 1.0 else 0.0 }(forecasts.filter { !it.isAlone }, weight) }

internal val MEAN_ALONE: Metric = mean { it.chances[it.caller] }
internal val BRIER_ALONE: Metric = mean { (it.chances[it.caller] - if (it.isAlone) 1 else 0).let { error -> error * error } }

private const val BINS = 10

/** One line of a reliability table: what was stated, on average, and how often it was true. */
internal class Bin(val count: Int, val stated: Double, val actual: Double)

/** The claims made by a forecast, each with whether it was true. */
internal typealias Claims = (Forecast) -> List<Pair<Double, Boolean>>

/** One claim for each player who may still have the card. */
internal val EVERY_PLAYER: Claims = { f -> f.chances.mapIndexedNotNull { seat, p -> if (p > 0) p to (seat == f.holder) else null } }

/** Only the favourite, be it a partner or the caller alone. */
internal val FAVOURITE: Claims = { f -> f.chances.indices.maxBy { f.chances[it] }.let { listOf(f.chances[it] to (it == f.holder)) } }
internal val ALONE: Claims = { f -> listOf(f.chances[f.caller] to f.isAlone) }

internal fun reliability(forecasts: List<Forecast>, claims: Claims, weight: (Forecast) -> Int = { 1 }): List<Bin?> {
    val counts = IntArray(BINS)
    val stated = DoubleArray(BINS)
    val actual = IntArray(BINS)
    for (forecast in forecasts) {
        val times = weight(forecast)
        if (times == 0) continue
        for ((chance, isTrue) in claims(forecast)) {
            val bin = (chance * BINS).toInt().coerceAtMost(BINS - 1)
            counts[bin] += times
            stated[bin] += times * chance
            if (isTrue) actual[bin] += times
        }
    }
    return List(BINS) { if (counts[it] == 0) null else Bin(counts[it], stated[it] / counts[it], actual[it].toDouble() / counts[it]) }
}

/** Expected calibration error: the average distance between what is stated and what is true. */
internal fun calibrationError(claims: Claims): Metric = { forecasts, weight ->
    val bins = reliability(forecasts, claims, weight).filterNotNull()
    bins.sumOf { it.count * abs(it.stated - it.actual) } / bins.sumOf { it.count }
}

/**
 * How much the favourite is overrated, on average, when given a chance from 40% to 90%. Bins where
 * it is underrated count as 0, so caution in some of them does not make up for the others.
 */
internal val OVERCONFIDENCE: Metric = { forecasts, weight ->
    val bins = reliability(forecasts, FAVOURITE, weight).subList(4, 9).filterNotNull()
    bins.sumOf { it.count * (it.stated - it.actual).coerceAtLeast(0.0) } / bins.sumOf { it.count }.coerceAtLeast(1)
}

/** Area under the ROC curve: how often a caller who is alone gets a higher chance of it than one who is not. */
internal val AUC_ALONE: Metric = { forecasts, weight ->
    val sorted = forecasts.sortedBy { it.chances[it.caller] }
    var below = 0.0
    var wins = 0.0
    var alone = 0.0
    var start = 0
    while (start < sorted.size) {
        var end = start
        var positives = 0.0
        var negatives = 0.0
        while (end < sorted.size && sorted[end].let { it.chances[it.caller] } == sorted[start].let { it.chances[it.caller] }) {
            if (sorted[end].isAlone) positives += weight(sorted[end]) else negatives += weight(sorted[end])
            end++
        }
        wins += positives * (below + negatives / 2)
        below += negatives
        alone += positives
        start = end
    }
    wins / (alone * below)
}

internal class Interval(val value: Double, val low: Double, val high: Double)

/**
 * The value of [metric] with its 95% interval, resampling whole games since the forecasts of a
 * game are not independent. With a [reference], of the same games, it is about the difference.
 */
internal fun interval(forecasts: List<Forecast>, metric: Metric, reference: List<Forecast>? = null, rounds: Int = 1000): Interval {
    val games = forecasts.map { it.game }.distinct()
    if (reference != null) require(reference.map { it.game }.distinct() == games) { "Not the same games" }
    val position = games.withIndex().associate { (index, game) -> game to index }
    fun value(weight: (Forecast) -> Int) = metric(forecasts, weight) - (reference?.let { metric(it, weight) } ?: 0.0)
    val values = DoubleArray(rounds)
    IntStream.range(0, rounds).parallel().forEach { round ->
        val random = SplittableRandom(round.toLong())
        val times = IntArray(games.size)
        repeat(games.size) { times[random.nextInt(games.size)]++ }
        values[round] = value { times[position.getValue(it.game)] }
    }
    values.sort()
    return Interval(value { 1 }, values[(rounds * 0.025).toInt()], values[(rounds * 0.975).toInt()])
}
