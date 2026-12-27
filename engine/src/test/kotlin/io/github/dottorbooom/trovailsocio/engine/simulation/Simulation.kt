package io.github.dottorbooom.trovailsocio.engine.simulation

import io.github.dottorbooom.trovailsocio.engine.*
import java.io.File
import java.util.stream.IntStream
import kotlin.math.exp
import kotlin.math.ln
import kotlin.random.Random
import kotlin.random.asJavaRandom

/** [SCORING] and [RULES] were looked at while tuning the estimate; the others were not. */
internal enum class BotKind { SCORING, RULES, HOLDOUT, DELAYED_REVEAL, RANDOM, MIXED_TABLE }

/** Whether callers call a card of their own as seldom as they naturally do, always or never. */
internal enum class Cohort { NATURAL, ALONE, WITH_PARTNER }

/** What the estimator said at the end of a trick, and what was true. */
internal class Observation(val trick: Int, val holder: Int, val estimate: PartnerEstimate, val candidates: Int) {
    val isSecret: Boolean get() = estimate.holderProbabilities.max() < 1.0
    val isHit: Boolean get() = estimate.mostLikelyPartner == holder
}

/** [asPlayer] are the observations of a defender who entered their own hand. */
internal class SimulatedGame(val isCallerAlone: Boolean, val asObserver: List<Observation>, val asPlayer: List<Observation>)

internal class Auction(val caller: Int, val called: Card, val target: Int)

/** The strongest single suit wins the auction; the called card is one of the best missing there. */
private fun auction(hands: List<Set<Card>>, random: Random, cohort: Cohort): Auction {
    fun strength(cards: List<Card>) = cards.sumOf { 3.0 + it.points * 0.3 + it.rank.ordinal * 0.3 }
    val options = hands.flatMapIndexed { seat, hand -> hand.groupBy { it.suit }.map { (suit, cards) -> Triple(seat, suit, cards) } }
    val (caller, suit, cards) = options.maxBy { strength(it.third) }
    val isAlone = random.nextDouble() < 0.05
    if (if (cohort == Cohort.NATURAL) isAlone else cohort == Cohort.ALONE) return Auction(caller, cards.random(random), DEFAULT_TARGET)
    val missing = Rank.entries.reversed().map { Card(it, suit) } - cards.toSet()
    // Bids push the called card down: each step is a coin toss.
    var index = 0
    while (index < missing.lastIndex && random.nextBoolean()) index++
    val called = missing[index]
    val target = if (called.rank == Rank.TWO) listOf(61, 65, 70, 75).random(random) else DEFAULT_TARGET
    return Auction(caller, called, target)
}

/** Every bot gets parameters of its own. */
private fun randomBotConfig(random: Random): BotConfig {
    val gaussian = random.asJavaRandom()
    fun Double.vary() = this * exp(0.4 * gaussian.nextGaussian())
    val typical = BotConfig()
    return BotConfig(
        temperature = typical.temperature.vary(),
        callerPoints = typical.callerPoints.vary(),
        partnerPoints = typical.partnerPoints.vary(),
        defenderPoints = typical.defenderPoints.vary(),
        expectedPointsPerPlayer = typical.expectedPointsPerPlayer.vary(),
        contest = typical.contest.vary().coerceAtMost(1.0),
        trumpCost = typical.trumpCost.vary(),
        trumpRankCost = typical.trumpRankCost.vary(),
        loadCost = typical.loadCost.vary(),
        figurePointCost = typical.figurePointCost.vary(),
        revealCost = typical.revealCost.vary(),
        covertFirst = typical.covertFirst.vary().coerceAtMost(1.0),
        covertLast = typical.covertLast.vary().coerceAtMost(1.0),
        covertStopPoints = typical.covertStopPoints.vary(),
    )
}

/** The table before the first card, and who sits there. Only a mixed table has a [callType]. */
internal class Seating(
    val setup: GameSetup,
    val called: Card,
    val hands: List<Set<Card>>,
    val bots: List<Bot>,
    val random: Random,
    val callType: CallType? = null,
) {
    val holder: Int = hands.indexOfFirst { called in it }

    /** Every moment of the game, from the start to the end. */
    fun play(): Sequence<Game> = generateSequence(Game.start(setup)) { game ->
        when (game.phase) {
            GamePhase.FINISHED -> null
            GamePhase.AWAITING_SUIT -> game.declareSuit(called.suit)
            GamePhase.PLAYING -> {
                val seat = game.currentPlayer!!
                val hand = hands[seat] - game.plays.map { it.card }.toSet()
                game.play(bots[seat].choose(game, hand.toList()))
            }
        }
    }
}

internal fun seat(seed: Int, kind: BotKind, cohort: Cohort = Cohort.NATURAL): Seating {
    val random = Random(seed)
    val mixed = if (kind == BotKind.MIXED_TABLE) mixedTableDeal(random, cohort) else null
    val hands = mixed?.hands ?: deal(random)
    val auction = mixed?.auction ?: auction(hands, random, cohort)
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
            BotKind.SCORING -> ScoringBot(randomBotConfig(random), role, seat, random)
            BotKind.RULES -> RuleBot(role, seat, random)
            BotKind.HOLDOUT -> HoldoutBot(role, seat, random)
            BotKind.DELAYED_REVEAL ->
                if (seat == holder && seat != auction.caller) DelayedRevealPartnerBot(seat, random) else HoldoutBot(role, seat, random)
            BotKind.RANDOM -> RandomBot(random)
            BotKind.MIXED_TABLE -> MixedTableBot(role, seat, random)
        }
    }
    return Seating(setup, auction.called, hands, bots, random, mixed?.type)
}

internal fun simulateGame(seed: Int, kind: BotKind, config: EstimatorConfig, cohort: Cohort = Cohort.NATURAL): SimulatedGame {
    val seating = seat(seed, kind, cohort)
    val setup = seating.setup
    val holder = seating.holder
    val me = (0 until PLAYER_COUNT).filter { it != setup.caller && it != holder }.random(seating.random)
    val mySetup = setup.copy(me = me, myHand = seating.hands[me])
    val estimator = PartnerEstimator(config, seed.toLong())
    val asObserver = mutableListOf<Observation>()
    val asPlayer = mutableListOf<Observation>()
    for (game in seating.play()) {
        if (game.plays.isNotEmpty() && game.currentTrick == null && game.phase != GamePhase.AWAITING_SUIT) {
            val trick = game.completedTricks.size
            asObserver += Observation(trick, holder, estimator.estimate(game), candidates = 4)
            asPlayer += Observation(trick, holder, estimator.estimate(Game.restore(mySetup, game.events)), candidates = 3)
        }
    }
    return SimulatedGame(holder == setup.caller, asObserver, asPlayer)
}

internal fun simulate(seeds: IntRange, kind: BotKind, config: EstimatorConfig, cohort: Cohort = Cohort.NATURAL): List<SimulatedGame> {
    val games = arrayOfNulls<SimulatedGame>(seeds.count())
    IntStream.range(0, games.size).parallel().forEach { games[it] = simulateGame(seeds.first + it, kind, config, cohort) }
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
    for (kind in listOf(BotKind.SCORING, BotKind.RULES)) {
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
