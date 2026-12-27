package io.github.dottorbooom.trovailsocio.engine

import java.io.Reader
import java.util.Properties

/** How players are expected to choose their cards. See estimator.properties for the meaning. */
public data class PolicyConfig(
    val epsilon: Double,
    val temperature: Double,
    val callerPoints: Double,
    val partnerPoints: Double,
    val defenderPoints: Double,
    val expectedPointsPerPlayer: Double,
    val contest: Double,
    val trumpCost: Double,
    val trumpRankCost: Double,
    val loadCost: Double,
    val figurePointCost: Double,
    val costDecay: Double,
    val revealCost: Double,
    val revealOpenFactor: Double,
    val revealLoneFactor: Double,
    val covertProbability: Double,
    val covertFirst: Double,
    val covertLast: Double,
    val covertStopPoints: Double,
)

/** Settings of [PartnerEstimator]. See estimator.properties for the meaning. */
public data class EstimatorConfig(
    val callerAlonePrior: Double,
    val callerSuitTilt: Double,
    val shownSamples: Int,
    val publicSamples: Int,
    val minEffectiveSamples: Int,
    val maxSampleFactor: Int,
    val policy: PolicyConfig,
) {
    /** Every setting, with the names used in estimator.properties. */
    public fun settings(): Map<String, Number> = linkedMapOf(
        "prior.callerAlone" to callerAlonePrior,
        "prior.callerSuitTilt" to callerSuitTilt,
        "samples.shown" to shownSamples,
        "samples.public" to publicSamples,
        "samples.minEffective" to minEffectiveSamples,
        "samples.maxFactor" to maxSampleFactor,
        "policy.epsilon" to policy.epsilon,
        "policy.temperature" to policy.temperature,
        "points.caller" to policy.callerPoints,
        "points.partner" to policy.partnerPoints,
        "points.defender" to policy.defenderPoints,
        "points.expectedPerPlayer" to policy.expectedPointsPerPlayer,
        "trick.contest" to policy.contest,
        "cost.trump" to policy.trumpCost,
        "cost.trumpRank" to policy.trumpRankCost,
        "cost.load" to policy.loadCost,
        "cost.figurePoint" to policy.figurePointCost,
        "cost.decay" to policy.costDecay,
        "cost.reveal" to policy.revealCost,
        "cost.revealOpenFactor" to policy.revealOpenFactor,
        "cost.revealLoneFactor" to policy.revealLoneFactor,
        "covert.probability" to policy.covertProbability,
        "covert.first" to policy.covertFirst,
        "covert.last" to policy.covertLast,
        "covert.stopPoints" to policy.covertStopPoints,
    )

    public companion object {
        /** The configuration shipped in estimator.properties. */
        public val DEFAULT: EstimatorConfig by lazy {
            val stream = checkNotNull(EstimatorConfig::class.java.getResourceAsStream("/estimator.properties"))
            stream.reader().use(::load)
        }

        public fun load(reader: Reader): EstimatorConfig {
            val properties = Properties().apply { load(reader) }
            return of(properties.stringPropertyNames().associateWith { properties.getProperty(it).trim() })
        }

        /** The opposite of [settings]. */
        public fun of(settings: Map<String, String>): EstimatorConfig {
            fun text(key: String) = requireNotNull(settings[key]) { "Missing setting: $key" }
            fun number(key: String) = text(key).toDouble()
            fun count(key: String) = text(key).toInt()
            return EstimatorConfig(
                callerAlonePrior = number("prior.callerAlone"),
                callerSuitTilt = number("prior.callerSuitTilt"),
                shownSamples = count("samples.shown"),
                publicSamples = count("samples.public"),
                minEffectiveSamples = count("samples.minEffective"),
                maxSampleFactor = count("samples.maxFactor"),
                policy = PolicyConfig(
                    epsilon = number("policy.epsilon"),
                    temperature = number("policy.temperature"),
                    callerPoints = number("points.caller"),
                    partnerPoints = number("points.partner"),
                    defenderPoints = number("points.defender"),
                    expectedPointsPerPlayer = number("points.expectedPerPlayer"),
                    contest = number("trick.contest"),
                    trumpCost = number("cost.trump"),
                    trumpRankCost = number("cost.trumpRank"),
                    loadCost = number("cost.load"),
                    figurePointCost = number("cost.figurePoint"),
                    costDecay = number("cost.decay"),
                    revealCost = number("cost.reveal"),
                    revealOpenFactor = number("cost.revealOpenFactor"),
                    revealLoneFactor = number("cost.revealLoneFactor"),
                    covertProbability = number("covert.probability"),
                    covertFirst = number("covert.first"),
                    covertLast = number("covert.last"),
                    covertStopPoints = number("covert.stopPoints"),
                ),
            )
        }
    }
}
