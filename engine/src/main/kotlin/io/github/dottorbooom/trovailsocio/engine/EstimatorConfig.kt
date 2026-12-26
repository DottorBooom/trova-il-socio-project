package io.github.dottorbooom.trovailsocio.engine

import java.io.Reader
import java.util.Properties

/** How players are expected to choose their cards. See estimator.properties for the meaning. */
public data class PolicyConfig(
    val epsilonPerCard: Double,
    val epsilonCap: Double,
    val temperature: Double,
    val callerPoints: Double,
    val partnerPoints: Double,
    val defenderPoints: Double,
    val friendLoad: Double,
    val enemyDump: Double,
    val uncertainLoad: Double,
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
    val shownSamples: Int,
    val publicSamples: Int,
    val minEffectiveSamples: Int,
    val maxSampleFactor: Int,
    val policy: PolicyConfig,
) {
    public companion object {
        /** The configuration shipped in estimator.properties. */
        public val DEFAULT: EstimatorConfig by lazy {
            val stream = checkNotNull(EstimatorConfig::class.java.getResourceAsStream("/estimator.properties"))
            stream.reader().use(::load)
        }

        public fun load(reader: Reader): EstimatorConfig {
            val properties = Properties().apply { load(reader) }
            fun text(key: String) = requireNotNull(properties.getProperty(key)) { "Missing setting: $key" }.trim()
            fun number(key: String) = text(key).toDouble()
            fun count(key: String) = text(key).toInt()
            return EstimatorConfig(
                callerAlonePrior = number("prior.callerAlone"),
                shownSamples = count("samples.shown"),
                publicSamples = count("samples.public"),
                minEffectiveSamples = count("samples.minEffective"),
                maxSampleFactor = count("samples.maxFactor"),
                policy = PolicyConfig(
                    epsilonPerCard = number("policy.epsilonPerCard"),
                    epsilonCap = number("policy.epsilonCap"),
                    temperature = number("policy.temperature"),
                    callerPoints = number("points.caller"),
                    partnerPoints = number("points.partner"),
                    defenderPoints = number("points.defender"),
                    friendLoad = number("expected.friendLoad"),
                    enemyDump = number("expected.enemyDump"),
                    uncertainLoad = number("expected.uncertain"),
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
