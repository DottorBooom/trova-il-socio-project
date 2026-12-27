package io.github.dottorbooom.trovailsocio.engine.simulation

import io.github.dottorbooom.trovailsocio.engine.EstimateTimeline
import io.github.dottorbooom.trovailsocio.engine.GameExport
import io.github.dottorbooom.trovailsocio.engine.GameExportCodec
import io.github.dottorbooom.trovailsocio.engine.PartnerEstimator
import java.io.File
import kotlin.math.abs
import kotlin.system.exitProcess

/** How the estimates of an exported game compare with those computed again here. */
internal data class ReplayReport(
    val steps: Int,
    /** Steps in which a probability, N or ESS is not the same to the last bit. */
    val differentSteps: List<Int>,
    val largestDifference: Double,
    /** Without canonical seats the random numbers were others: only sampling noise can be told apart from an error. */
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
        mustBeExact = export.record.canonicalSeats,
    )
}

/** Arguments: exported files, or directories of them. Fails if a game that must be repeated exactly is not. */
internal object Replay {
    @JvmStatic
    fun main(args: Array<String>) {
        val files = args.flatMap { path -> File(path).let { if (it.isDirectory) it.listFiles().orEmpty().sorted() else listOf(it) } }
        require(files.isNotEmpty()) { "No files to replay" }
        val results = files.map { file ->
            runCatching { replay(GameExportCodec.decode(file.readText())) }
                .onSuccess { println("${file.name}: ${describe(it)}") }
                .onFailure { println("${file.name}: cannot be read: ${it.message}") }
        }
        if (results.any { it.getOrNull()?.isFailure != false }) exitProcess(1)
    }

    private fun describe(report: ReplayReport): String {
        val difference = "largest difference ${report.largestDifference} in ${report.differentSteps.size} of ${report.steps} steps"
        return when {
            report.isExact -> "exact, ${report.steps} steps"
            report.mustBeExact -> "NOT EXACT, $difference"
            else -> "game from before canonical seats, $difference, which may be sampling noise"
        }
    }
}
