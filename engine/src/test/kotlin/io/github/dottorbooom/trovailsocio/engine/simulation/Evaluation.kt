package io.github.dottorbooom.trovailsocio.engine.simulation

import io.github.dottorbooom.trovailsocio.engine.EstimatorConfig
import java.io.File

/** The two points of view: somebody who only watches, and a defender who entered their hand. */
internal val VIEWS = listOf("observer", "hand")

internal class Row(val kind: BotKind, val cohort: Cohort, val view: String, val forecast: Forecast)

/**
 * Writes the estimates of simulated games to a file, to be compared by [Evaluate].
 * Arguments: file, kind of bots, cohort, number of games, first seed, samples per hypothesis and,
 * to try other settings, a file like estimator.properties.
 */
internal object Record {
    @JvmStatic
    fun main(args: Array<String>) {
        val (path, kindName, cohortName) = args
        val (count, firstSeed, samples) = args.slice(3..5).map(String::toInt)
        val kind = BotKind.valueOf(kindName)
        val settings = args.getOrNull(6)?.let { File(it).reader().use(EstimatorConfig::load) } ?: EstimatorConfig.DEFAULT
        val config = settings.copy(shownSamples = samples, publicSamples = samples)
        val games = simulate(firstSeed until firstSeed + count, kind, config, Cohort.valueOf(cohortName))
        File(path).printWriter().use { out ->
            games.forEachIndexed { index, game ->
                for ((view, observations) in VIEWS.zip(listOf(game.asObserver, game.asPlayer))) for (it in observations) {
                    val estimate = it.estimate
                    val cells = listOf(kind, cohortName, view, firstSeed + index, it.trick, estimate.caller, it.holder, estimate.effectiveSamples ?: "")
                    out.println((cells + estimate.holderProbabilities).joinToString(","))
                }
            }
        }
    }
}

internal fun read(path: String): List<Row> = File(path).readLines().map { line ->
    val cells = line.split(",")
    val numbers = cells.subList(3, 7).map(String::toInt)
    val forecast = Forecast(numbers[0], numbers[1], numbers[2], numbers[3], cells.drop(8).map(String::toDouble), cells[7].toDoubleOrNull())
    Row(BotKind.valueOf(cells[0]), Cohort.valueOf(cells[1]), cells[2], forecast)
}

/**
 * Compares versions of the estimate on the same games, printing Markdown tables.
 * Arguments: one or more "name=directory of recorded files"; differences are from the first one.
 */
internal object Evaluate {
    private val METRICS = listOf(
        "Log loss" to LOG_LOSS,
        "Log loss, partner only" to LOG_LOSS_PARTNER,
        "Log loss, alone or not" to LOG_LOSS_ALONE,
        "Top-1" to TOP_1,
        "Brier" to BRIER,
        "ECE, every player" to calibrationError(EVERY_PLAYER),
        "ECE, favourite" to calibrationError(FAVOURITE),
        "Overconfidence" to OVERCONFIDENCE,
    )
    private val ALONE_METRICS = listOf("Mean P(alone)" to MEAN_ALONE, "Brier of P(alone)" to BRIER_ALONE, "ECE of P(alone)" to calibrationError(ALONE))
    private val BLOCKS = listOf("1-7" to 1..7, "1-2" to 1..2, "3-5" to 3..5, "6-7" to 6..7)

    @JvmStatic
    fun main(args: Array<String>) {
        val versions = args.associate { arg ->
            val (name, directory) = arg.split("=")
            name to File(directory).listFiles().orEmpty().sorted().flatMap { read(it.path) }
        }
        val groups = versions.values.flatten().map { Triple(it.kind, it.cohort != Cohort.NATURAL, it.view) }.distinct()
        for ((kind, isBalanced, view) in groups.sortedWith(compareBy({ it.second }, { it.first }, { VIEWS.indexOf(it.third) }))) {
            val all = versions.mapValues { (_, rows) ->
                rows.filter { it.kind == kind && (it.cohort != Cohort.NATURAL) == isBalanced && it.view == view }.map { it.forecast }
            }.filterValues { it.isNotEmpty() }
            println("\n### $kind, $view" + if (isBalanced) ", as many callers alone as not" else "")
            if (isBalanced) reportAlone(all.mapValues { (_, f) -> f.filter { it.isSecret } }) else report(all)
        }
    }

    private fun report(all: Map<String, List<Forecast>>) {
        val secret = all.mapValues { (_, forecasts) -> forecasts.filter { it.isSecret } }
        table(METRICS + ALONE_METRICS, secret)

        header("Trick", listOf("still secret") + all.keys.flatMap { listOf("$it, secret", "$it, all games") })
        for (trick in 1..7) {
            val cells = all.keys.flatMap { name ->
                listOf(secret, all).map { TOP_1(it.getValue(name).filter { f -> f.trick == trick }) { 1 } }.map { "%.1f".format(100 * it) }
            }
            line("$trick", listOf(secret.values.first().count { it.trick == trick && !it.isAlone }.toString()) + cells)
        }

        header("Stated", all.keys.map { "$it: stated, true (cases)" })
        val bins = secret.values.map { reliability(it, EVERY_PLAYER) }
        for (bin in bins.first().indices) line("${bin * 10}-${bin * 10 + 10}%", bins.map { bin(it[bin]) })

        header("Favourite", all.keys.map { "$it: stated, true (cases)" })
        val favourites = secret.values.map { reliability(it, FAVOURITE) }
        for (bin in favourites.first().indices) if (favourites.any { it[bin] != null }) line("${bin * 10}-${bin * 10 + 10}%", favourites.map { bin(it[bin]) })

        header("P(alone)", all.keys.map { "$it: stated, true (cases)" })
        val alone = secret.values.map { reliability(it, ALONE) }
        for (bin in alone.first().indices) if (alone.any { it[bin] != null }) line("${bin * 10}-${bin * 10 + 10}%", alone.map { bin(it[bin]) })

        header("Version", listOf("ESS min", "ESS 5th percentile", "ESS median", "favourite above 70%", "mean P(alone) if alone", "if not"))
        secret.forEach { (name, forecasts) ->
            val confident = forecasts.count { it.chances.max() > 0.7 }.toDouble() / forecasts.size
            line(name, samples(forecasts) + "%.1f%%".format(100 * confident) + aloneMeans(forecasts))
        }
    }

    private fun reportAlone(secret: Map<String, List<Forecast>>) {
        val metrics = BLOCKS.map { (name, tricks) ->
            val auc: Metric = { forecasts, weight -> AUC_ALONE(forecasts.filter { it.trick in tricks }, weight) }
            "ROC AUC, tricks $name" to auc
        }
        table(metrics, secret)
        header("Version", listOf("ESS min", "ESS 5th percentile", "ESS median", "mean P(alone) if alone", "if not", "forecasts alone", "forecasts not"))
        secret.forEach { (name, f) -> line(name, samples(f) + aloneMeans(f) + listOf(f.count { it.isAlone }, f.count { !it.isAlone }).map(Int::toString)) }
    }

    private fun table(metrics: List<Pair<String, Metric>>, versions: Map<String, List<Forecast>>) {
        val reference = versions.values.first()
        header("Metric", versions.keys.flatMapIndexed { index, name -> if (index == 0) listOf(name) else listOf(name, "difference") })
        for ((name, metric) in metrics) {
            line(name, versions.values.flatMapIndexed { index, forecasts ->
                val value = interval(forecasts, metric).let { "%.4f [%.4f, %.4f]".format(it.value, it.low, it.high) }
                if (index == 0) listOf(value) else {
                    listOf(value, interval(forecasts, metric, reference).let { "%+.4f [%+.4f, %+.4f]".format(it.value, it.low, it.high) })
                }
            })
        }
    }

    private fun samples(forecasts: List<Forecast>): List<String> {
        val sorted = forecasts.mapNotNull { it.effectiveSamples }.sorted()
        return listOf(sorted.first(), sorted[sorted.size / 20], sorted[sorted.size / 2]).map { "%.0f".format(it) }
    }

    private fun aloneMeans(forecasts: List<Forecast>) =
        listOf(true, false).map { isAlone -> "%.2f%%".format(100 * MEAN_ALONE(forecasts.filter { it.isAlone == isAlone }) { 1 }) }

    private fun bin(bin: Bin?) = bin?.let { "%.1f, %.1f (%d)".format(100 * it.stated, 100 * it.actual, it.count) } ?: "-"

    private fun header(first: String, others: List<String>) {
        println()
        line(first, others)
        line("---", others.map { "--:" })
    }

    private fun line(first: String, others: List<String>) = println("| " + (listOf(first) + others).joinToString(" | ") + " |")
}
