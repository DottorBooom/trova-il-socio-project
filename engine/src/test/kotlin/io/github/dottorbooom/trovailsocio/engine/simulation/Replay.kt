package io.github.dottorbooom.trovailsocio.engine.simulation

import io.github.dottorbooom.trovailsocio.engine.ENGINE_MATH
import io.github.dottorbooom.trovailsocio.engine.EstimateTimeline
import io.github.dottorbooom.trovailsocio.engine.GameExport
import io.github.dottorbooom.trovailsocio.engine.GameExportCodec
import io.github.dottorbooom.trovailsocio.engine.PartnerEstimator
import java.io.File
import java.util.zip.ZipFile
import kotlin.math.abs
import kotlin.system.exitProcess

/** How the estimates of an exported game compare with those computed again here. */
internal data class ReplayReport(
    val steps: Int,
    /** Steps in which a probability, N or ESS is not the same to the last bit. */
    val differentSteps: List<Int>,
    val largestDifference: Double,
    /** Without canonical seats the random numbers were others, and other maths may differ in the last bits. */
    val mustBeExact: Boolean,
) {
    val isExact: Boolean get() = differentSteps.isEmpty()
    val isFailure: Boolean get() = mustBeExact && !isExact
}

internal fun replay(export: GameExport): ReplayReport {
    val repeated = EstimateTimeline(PartnerEstimator(export.config, export.seed)).update(export.game)
    val pairs = export.steps.map { it.estimate }.zip(repeated)
    fun bits(values: List<Double?>) = values.map { it?.toBits() }
    return ReplayReport(
        steps = pairs.size,
        differentSteps = pairs.indices.filter { index ->
            val (recorded, now) = pairs[index]
            bits(recorded.holderProbabilities + recorded.effectiveSamples) != bits(now.holderProbabilities + now.effectiveSamples) ||
                recorded.samples != now.samples
        },
        largestDifference = pairs.maxOf { (a, b) -> a.holderProbabilities.zip(b.holderProbabilities) { x, y -> abs(x - y) }.max() },
        mustBeExact = export.record.canonicalSeats && export.engineMath == ENGINE_MATH,
    )
}

/** The names and contents of the games in [path]: a file, a whole archive (.zip) or a directory of both. */
internal fun readGames(path: File): List<Pair<String, String>> = when {
    path.isDirectory -> path.listFiles().orEmpty().sorted().flatMap(::readGames)
    path.extension == "zip" -> ZipFile(path).use { zip ->
        zip.entries().asSequence().map { it.name to zip.getInputStream(it).readBytes().decodeToString() }.toList()
    }
    else -> listOf(path.name to path.readText())
}

/** Arguments: exported games, archives or directories of them. Fails if a game that must be repeated exactly is not. */
internal object Replay {
    @JvmStatic
    fun main(args: Array<String>) {
        val games = args.flatMap { readGames(File(it)) }
        require(games.isNotEmpty()) { "No games to replay" }
        val results = games.map { (name, text) ->
            runCatching {
                val export = GameExportCodec.decode(text)
                replay(export).also { println("$name: ${describe(it)} (version ${export.appVersion}, engine ${export.engineCommit})") }
            }.onFailure { println("$name: cannot be read: ${it.message}") }
        }
        println("${results.count { it.getOrNull()?.isExact == true }} of ${games.size} games are exact")
        if (results.any { it.getOrNull()?.isFailure != false }) exitProcess(1)
    }

    private fun describe(report: ReplayReport): String {
        val difference = "largest difference ${report.largestDifference} in ${report.differentSteps.size} of ${report.steps} steps"
        return when {
            report.isExact -> "exact, ${report.steps} steps"
            report.mustBeExact -> "NOT EXACT, $difference"
            else -> "$difference: computed before canonical seats or with other maths, so it may not be exact"
        }
    }
}
