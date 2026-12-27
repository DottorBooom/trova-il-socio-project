package io.github.dottorbooom.trovailsocio.engine.simulation

import io.github.dottorbooom.trovailsocio.engine.Card
import java.io.File
import java.security.MessageDigest
import kotlin.math.abs

// The rule of docs/third-bot-protocol.md, frozen together with the third held-out bot.

private const val DECISION_ROUNDS = 10_000

/** The same observations, estimated by two versions. Only those made while the partner is secret. */
internal class Comparison(old: List<Forecast>, new: List<Forecast>) {
    val old: List<Forecast> = old.filter { it.isSecret }
    val new: List<Forecast> = new.filter { it.isSecret }

    init {
        fun keys(forecasts: List<Forecast>) = forecasts.map { listOf(it.game, it.trick, it.caller, it.holder) }
        require(keys(old) == keys(new) && keys(this.old) == keys(this.new)) { "Not the same observations" }
        for (it in old + new) require(it.chances.all { p -> p in 0.0..1.0 } && abs(it.chances.sum() - 1) < 1e-9) { "Not probabilities: ${it.chances}" }
    }

    fun difference(metric: Metric, rounds: Int) = interval(new, metric, old, rounds)
}

/** Something that can block a release, whatever the main measure says. */
internal class Veto(val name: String, val view: String, val old: Double, val new: Double, val difference: Interval, val isTriggered: Boolean)

internal class Decision(val primary: Interval, val views: Map<String, Interval>, val vetoes: List<Veto>) {
    val isBetter: Boolean get() = primary.high < 0 && views.values.all { it.value <= 0 }
    val isGo: Boolean get() = isBetter && vetoes.none { it.isTriggered }
}

/**
 * [natural] and [balanced] are by point of view; the latter has as many callers alone as not.
 * [weakCalls] are the natural games with a short call or a gamble.
 */
internal fun decide(
    natural: Map<String, Comparison>,
    balanced: Map<String, Comparison>,
    weakCalls: Set<Int>,
    rounds: Int = DECISION_ROUNDS,
): Decision {
    val vetoes = mutableListOf<Veto>()
    fun check(name: String, view: String, comparison: Comparison, metric: Metric, isTriggered: (Interval) -> Boolean) {
        val difference = comparison.difference(metric, rounds)
        vetoes += Veto(name, view, metric(comparison.old) { 1 }, metric(comparison.new) { 1 }, difference, isTriggered(difference))
    }
    for ((view, all) in natural) {
        check("V1 ECE, favourite", view, all, calibrationError(FAVOURITE)) { it.value > 0.015 && it.low > 0 }
        check("V2 overconfidence", view, all, OVERCONFIDENCE) { it.value > 0.02 && it.low > 0 }
        check("V3 ROC AUC, alone", view, balanced.getValue(view), AUC_ALONE) { it.value < -0.02 && it.high < 0 }
        val weak = Comparison(all.old.filter { it.game in weakCalls }, all.new.filter { it.game in weakCalls })
        check("V4 log loss, short calls and gambles", view, weak, LOG_LOSS) { it.low > 0 }
        check("V5 ECE, P(alone)", view, all, calibrationError(ALONE)) { it.value > 0.01 && it.low > 0 }
        check("V5 log loss, alone or not", view, all, LOG_LOSS_ALONE) { it.value > 0.005 && it.low > 0 }
    }
    val both = natural.values.toList()
    val split = both.first().new.size
    val meanOfViews: Metric = { forecasts, weight ->
        (LOG_LOSS(forecasts.subList(0, split), weight) + LOG_LOSS(forecasts.subList(split, forecasts.size), weight)) / 2
    }
    return Decision(
        primary = Comparison(both.flatMap { it.old }, both.flatMap { it.new }).difference(meanOfViews, rounds),
        views = natural.mapValues { it.value.difference(LOG_LOSS, rounds) },
        vetoes = vetoes,
    )
}

private fun readAll(directory: String) = File(directory).listFiles { file -> file.name.startsWith("MIXED_TABLE") }.orEmpty().sorted().flatMap { read(it.path) }

private fun table(row: Row) = seat(row.forecast.game, row.kind, row.cohort)

private fun show(it: Interval) = "%+.4f [%+.4f, %+.4f]".format(it.value, it.low, it.high)

/** Arguments: the directories recorded with the released engine and with the new one. */
internal object Decide {
    @JvmStatic
    fun main(args: Array<String>) {
        val (old, new) = args.take(2).map(::readAll)
        fun compare(view: String, isNatural: Boolean): Comparison {
            fun pick(rows: List<Row>) = rows.filter { it.view == view && (it.cohort == Cohort.NATURAL) == isNatural }.map { it.forecast }
            return Comparison(pick(old), pick(new))
        }
        val weak = old.filter { it.cohort == Cohort.NATURAL }.distinctBy { it.forecast.game }
            .filter { table(it).callType != CallType.STRONG }.map { it.forecast.game }.toSet()
        val decision = decide(VIEWS.associateWith { compare(it, true) }, VIEWS.associateWith { compare(it, false) }, weak)
        println("| Log loss, new - old | Difference |\n|---|--:|\n| **Mean of the two views** | ${show(decision.primary)} |")
        decision.views.forEach { (view, difference) -> println("| $view | ${show(difference)} |") }
        println("\n| Veto | View | Old | New | Difference | Triggered |\n|---|---|--:|--:|--:|---|")
        for (it in decision.vetoes) {
            println("| ${it.name} | ${it.view} | %.4f | %.4f | ${show(it.difference)} | ${if (it.isTriggered) "YES" else "no"} |".format(it.old, it.new))
        }
        println("\nClearly better: ${decision.isBetter}. Decision: ${if (decision.isGo) "GO" else "NO-GO"}")
    }
}

/** Arguments: one or more "name=directory"; differences are from the first one. Only a description. */
internal object Describe {
    private val METRICS = listOf(
        "Log loss" to LOG_LOSS, "Log loss, partner only" to LOG_LOSS_PARTNER, "Log loss, alone or not" to LOG_LOSS_ALONE,
        "Top-1" to TOP_1, "Mean P(alone)" to MEAN_ALONE,
    )

    @JvmStatic
    fun main(args: Array<String>) {
        val versions = args.associate { arg -> arg.split("=").let { (name, path) -> name to readAll(path).filter { it.cohort == Cohort.NATURAL } } }
        val tables = versions.values.first().distinctBy { it.forecast.game }.associate { it.forecast.game to table(it) }
        fun bot(it: Seating, seat: Int) = it.bots[seat] as MixedTableBot
        val groupings: List<(Seating) -> Enum<*>?> = listOf(
            { it.callType },
            { bot(it, it.setup.caller).rhythm },
            { if (it.holder == it.setup.caller) null else bot(it, it.holder).cover },
        )
        for (view in VIEWS) {
            println("\n### $view\n\n| Games | Metric | " + versions.keys.flatMapIndexed { i, name -> if (i == 0) listOf(name) else listOf(name, "difference") }.joinToString(" | ") + " |")
            println("|---|---|" + "--:|".repeat(2 * versions.size - 1))
            val groups = groupings.flatMap { grouping ->
                tables.entries.groupBy({ grouping(it.value) }, { it.key }).toList().filter { it.first != null }.sortedBy { it.first!!.ordinal }
            }
            for ((group, games) in groups) {
                val chosen = games.toSet()
                val picked = versions.values.map { rows -> rows.filter { it.view == view && it.forecast.game in chosen }.map { it.forecast } }
                val alone = picked.first().filter { it.isSecret }.let { all -> all.count { it.isAlone }.toDouble() / all.size }
                for ((name, metric) in METRICS) {
                    val cells = picked.flatMapIndexed { index, forecasts ->
                        val comparison = Comparison(picked.first(), forecasts)
                        listOf("%.4f".format(metric(comparison.new) { 1 })) + if (index == 0) emptyList() else listOf(show(comparison.difference(metric, 1000)))
                    }
                    println("| $group, ${games.size} games, alone %.2f%% | $name | ".format(100 * alone) + cells.joinToString(" | ") + " |")
                }
            }
        }
    }
}

/** Arguments: kind of bots, cohort, number of games, first seed. */
internal object Fingerprint {
    @JvmStatic
    fun main(args: Array<String>) {
        val digest = MessageDigest.getInstance("SHA-256")
        val first = args[3].toInt()
        for (seed in first until first + args[2].toInt()) {
            val table = seat(seed, BotKind.valueOf(args[0]), Cohort.valueOf(args[1]))
            val end = table.play().last()
            val cards = end.plays.joinToString(" ") { "${it.player}:${it.card.index}" }
            digest.update("$seed ${end.setup.caller} ${table.called.index} ${end.setup.target} $cards ${table.hands.map { it.map(Card::index) }}\n".toByteArray())
        }
        println("${args.joinToString(" ")}: " + digest.digest().joinToString("") { "%02x".format(it) })
    }
}
