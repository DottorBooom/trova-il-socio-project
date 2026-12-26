package io.github.dottorbooom.trovailsocio.engine.simulation

import io.github.dottorbooom.trovailsocio.engine.*
import java.io.File
import java.util.stream.IntStream
import kotlin.math.exp
import kotlin.math.ln
import kotlin.random.Random
import kotlin.random.asJavaRandom

internal enum class BotKind { SCORING, RULES }

/** What the estimator said at the end of a trick, and what was true. */
internal class Observation(val trick: Int, val holder: Int, val estimate: PartnerEstimate, val candidates: Int) {
    val isSecret: Boolean get() = estimate.holderProbabilities.max() < 1.0
    val isHit: Boolean get() = estimate.mostLikelyPartner == holder
}

/** [asPlayer] are the observations of a defender who entered their own hand. */
internal class SimulatedGame(val isCallerAlone: Boolean, val asObserver: List<Observation>, val asPlayer: List<Observation>)

private class Auction(val caller: Int, val called: Card, val target: Int)

/** The strongest single suit wins the auction; the called card is one of the best missing there. */
private fun auction(hands: List<Set<Card>>, random: Random): Auction {
    fun strength(cards: List<Card>) = cards.sumOf { 3.0 + it.points * 0.3 + it.rank.ordinal * 0.3 }
    val options = hands.flatMapIndexed { seat, hand -> hand.groupBy { it.suit }.map { (suit, cards) -> Triple(seat, suit, cards) } }
    val (caller, suit, cards) = options.maxBy { strength(it.third) }
    if (random.nextDouble() < 0.05) return Auction(caller, cards.random(random), DEFAULT_TARGET)
    val missing = Rank.entries.reversed().map { Card(it, suit) } - cards.toSet()
    // Bids push the called card down: each step is a coin toss.
    var index = 0
    while (index < missing.lastIndex && random.nextBoolean()) index++
    val called = missing[index]
    val target = if (called.rank == Rank.TWO) listOf(61, 65, 70, 75).random(random) else DEFAULT_TARGET
    return Auction(caller, called, target)
}

/** Every bot gets parameters of its own, usually well away from the estimator's. */
private fun perturbed(config: PolicyConfig, random: Random): PolicyConfig {
    val gaussian = random.asJavaRandom()
    fun Double.vary() = this * exp(0.4 * gaussian.nextGaussian())
    return config.copy(
        epsilon = 0.08,
        // Fixed on purpose: tuning the estimator must not make the bots easier to read.
        temperature = 1.0.vary(),
        callerPoints = config.callerPoints.vary(),
        partnerPoints = config.partnerPoints.vary(),
        defenderPoints = config.defenderPoints.vary(),
        expectedPointsPerPlayer = config.expectedPointsPerPlayer.vary(),
        contest = config.contest.vary().coerceAtMost(1.0),
        trumpCost = config.trumpCost.vary(),
        trumpRankCost = config.trumpRankCost.vary(),
        loadCost = config.loadCost.vary(),
        figurePointCost = config.figurePointCost.vary(),
        revealCost = config.revealCost.vary(),
        covertFirst = config.covertFirst.vary().coerceAtMost(1.0),
        covertLast = config.covertLast.vary().coerceAtMost(1.0),
        covertStopPoints = config.covertStopPoints.vary(),
    )
}

internal fun simulateGame(seed: Int, kind: BotKind, config: EstimatorConfig): SimulatedGame {
    val random = Random(seed)
    val hands = deal(random)
    val auction = auction(hands, random)
    val holder = hands.indexOfFirst { auction.called in it }
    val blind = auction.called.rank == Rank.TWO && auction.target >= 70
    val setup = GameSetup(
        NAMES, auction.caller, auction.called.rank, auction.called.suit.takeUnless { blind },
        opener = random.nextInt(PLAYER_COUNT), target = auction.target,
    )
    val bots = List(PLAYER_COUNT) { seat ->
        val role = when {
            seat == auction.caller -> if (holder == seat) Role.LONE_CALLER else Role.CALLER
            seat == holder -> if (random.nextBoolean()) Role.OPEN_PARTNER else Role.COVERT_PARTNER
            else -> Role.DEFENDER
        }
        when (kind) {
            BotKind.SCORING -> ScoringBot(perturbed(EstimatorConfig.DEFAULT.policy, random), role, seat, random)
            BotKind.RULES -> RuleBot(role, seat, random)
        }
    }

    val me = (0 until PLAYER_COUNT).filter { it != auction.caller && it != holder }.random(random)
    val mySetup = setup.copy(me = me, myHand = hands[me])
    val estimator = PartnerEstimator(config, seed.toLong())
    val asObserver = mutableListOf<Observation>()
    val asPlayer = mutableListOf<Observation>()
    var game = Game.start(setup)
    while (game.phase != GamePhase.FINISHED) {
        if (game.phase == GamePhase.AWAITING_SUIT) {
            game = game.declareSuit(auction.called.suit)
        } else {
            val seat = game.currentPlayer!!
            val hand = hands[seat] - game.plays.map { it.card }.toSet()
            game = game.play(bots[seat].choose(game, hand.toList()))
        }
        if (game.currentTrick == null && game.phase != GamePhase.AWAITING_SUIT) {
            val trick = game.completedTricks.size
            asObserver += Observation(trick, holder, estimator.estimate(game), candidates = 4)
            asPlayer += Observation(trick, holder, estimator.estimate(Game.restore(mySetup, game.events)), candidates = 3)
        }
    }
    return SimulatedGame(holder == auction.caller, asObserver, asPlayer)
}

internal fun simulate(seeds: IntRange, kind: BotKind, config: EstimatorConfig): List<SimulatedGame> {
    val games = arrayOfNulls<SimulatedGame>(seeds.count())
    IntStream.range(0, games.size).parallel().forEach { games[it] = simulateGame(seeds.first + it, kind, config) }
    return games.map { it!! }
}

private fun percent(value: Double) = "%5.1f%%".format(value * 100)

private fun report(title: String, observations: List<Observation>, chance: Double) {
    println("\n$title (chance: ${percent(chance).trim()})")
    println("trick | right, all games | still secret | right while secret | mean P(partner) while secret")
    for (trick in 1..HAND_SIZE) {
        val all = observations.filter { it.trick == trick }
        val secret = all.filter { it.isSecret }
        val hits = percent(all.count { it.isHit }.toDouble() / all.size)
        if (secret.isEmpty()) {
            println("  $trick   |      $hits      |       0      |         -          |      -")
            continue
        }
        val rate = secret.count { it.isHit }.toDouble() / secret.size
        val given = secret.map { it.estimate.holderProbabilities[it.holder] }.average()
        val count = secret.size.toString().padStart(4)
        println("  $trick   |      $hits      |     $count     |       ${percent(rate)}       |      ${percent(given)}")
    }
}

/** Whether a stated 60% really comes true 60% of the times. */
private fun reportCalibration(observations: List<Observation>) {
    println("\nCalibration while secret: stated probability -> how often it was true")
    observations.filter { it.isSecret }
        .flatMap { o -> o.estimate.holderProbabilities.mapIndexed { seat, p -> p to (seat == o.holder) } }
        .filter { it.first > 0 }
        .groupBy { (it.first * 10).toInt().coerceAtMost(9) }.toSortedMap()
        .forEach { (_, group) ->
            val stated = percent(group.map { it.first }.average())
            println("  $stated -> ${percent(group.count { it.second }.toDouble() / group.size)}  (${group.size} cases)")
        }
}

internal fun logLoss(observations: List<Observation>): Double =
    observations.filter { it.isSecret }.map { -ln(it.estimate.holderProbabilities[it.holder].coerceAtLeast(1e-6)) }.average()

/** Arguments: number of games, first seed, samples per hypothesis, alternative properties file. */
internal fun main(args: Array<String>) {
    val count = args.getOrNull(0)?.toInt() ?: 1000
    val firstSeed = args.getOrNull(1)?.toInt() ?: 1_000_000
    val samples = args.getOrNull(2)?.toInt() ?: 500
    val base = args.getOrNull(3)?.let { path -> File(path).reader().use(EstimatorConfig::load) } ?: EstimatorConfig.DEFAULT
    val config = base.copy(shownSamples = samples, publicSamples = samples, minEffectiveSamples = 50)
    for (kind in BotKind.entries) {
        val start = System.nanoTime()
        val games = simulate(firstSeed until firstSeed + count, kind, config)
        val (alone, withPartner) = games.partition { it.isCallerAlone }
        println("\n===== $kind bots: ${games.size} games, ${withPartner.size} with a partner, ${(System.nanoTime() - start) / 1_000_000_000} s")
        report("Observer", withPartner.flatMap { it.asObserver }, 0.25)
        report("Defender who entered their hand", withPartner.flatMap { it.asPlayer }, 1 / 3.0)
        reportCalibration(games.flatMap { it.asObserver })
        println("Log loss while secret: %.3f".format(logLoss(games.flatMap { it.asObserver })))
        if (alone.isNotEmpty()) {
            val given = alone.flatMap { it.asObserver }.filter { it.isSecret }.groupBy { it.trick }.toSortedMap()
                .map { (trick, all) -> "$trick: ${percent(all.map { it.estimate.callerAloneProbability }.average()).trim()}" }
            println("Mean P(alone) when the caller is alone, by trick: ${given.joinToString()}")
        }
    }
}
