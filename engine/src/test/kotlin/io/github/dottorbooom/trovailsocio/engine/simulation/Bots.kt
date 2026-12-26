package io.github.dottorbooom.trovailsocio.engine.simulation

import io.github.dottorbooom.trovailsocio.engine.*
import kotlin.math.exp
import kotlin.random.Random

/** A simulated player. Bots see only the public game, their own hand and their own role. */
internal interface Bot {
    fun choose(game: Game, hand: List<Card>): Card
}

/**
 * A rough guess of who has the called card, unrelated to the Monte Carlo estimate: whoever gives
 * points to the caller is suspected, whoever gives them to the others is not.
 */
internal fun suspicion(game: Game, strength: Double): DoubleArray {
    val caller = game.setup.caller
    val evidence = DoubleArray(PLAYER_COUNT)
    val firstUseful = if (game.setup.isFirstTrickBlind) 1 else 0
    for (trick in game.tricks.drop(firstUseful)) {
        for (index in 1 until trick.plays.size) {
            val play = trick.plays[index]
            val leader = winningPlay(trick.plays.take(index), game.trump)!!
            if (winningPlay(trick.plays.take(index + 1), game.trump) != leader) continue
            evidence[play.player] += strength * play.card.points * if (leader.player == caller) 1.0 else -0.5
        }
    }
    val weights = DoubleArray(PLAYER_COUNT) { if (it == caller) 0.0 else exp(evidence[it]) }
    val total = weights.sum()
    return DoubleArray(PLAYER_COUNT) { if (it == caller) 0.05 else 0.95 * weights[it] / total }
}

/** Uses the same kind of scores as the estimator, but with its own parameters and beliefs. */
internal class ScoringBot(
    private val config: PolicyConfig,
    private val role: Role,
    private val seat: Int,
    private val random: Random,
) : Bot {
    private val suspicionStrength = random.nextDouble(0.05, 0.25)

    override fun choose(game: Game, hand: List<Card>): Card {
        // Before the declaration only the caller could know the trump: play as if it was any suit.
        val trump = game.trump ?: Suit.entries.random(random)
        val called = game.calledCard?.index ?: -1
        val policy = PlayPolicy(config, trump, called, game.setup.caller)
        val played = game.plays.fold(0L) { mask, play -> mask or bit(play.card.index) }
        val context = policy.context(
            seat, game.currentTrick?.plays.orEmpty(), game.completedTricks.size, played, suspicion(game, suspicionStrength),
        )
        val mask = hand.fold(0L) { all, card -> all or bit(card.index) }
        val effectiveRole = if (game.trump == null && role != Role.CALLER) Role.DEFENDER else role
        var left = random.nextDouble()
        return hand.firstOrNull { card ->
            left -= policy.probability(context, mask, effectiveRole.ordinal, card.index)
            left < 0
        } ?: hand.last()
    }
}

/** Follows plain rules of thumb, with no scores in common with the estimator. */
internal class RuleBot(private val role: Role, private val seat: Int, private val random: Random) : Bot {
    private val mistakes = 0.1

    override fun choose(game: Game, hand: List<Card>): Card {
        if (random.nextDouble() < mistakes) return hand.random(random)
        val trump = game.trump
        val table = game.currentTrick?.plays.orEmpty()
        val points = table.sumOf { it.card.points }
        // Cheapest card to give up: no trumps, no points, low rank.
        val cheapest = hand.minBy { (if (it.suit == trump) 8 else 0) + it.points * 2 + it.rank.ordinal * 0.1 }
        val leader = winningPlay(table, trump) ?: return cheapest

        val isLast = table.size == PLAYER_COUNT - 1
        val plain = hand.filter { it.suit != trump }
        if (isFriend(game, leader.player, points)) {
            val isSafe = isLast || (leader.card.suit == trump && leader.card.rank >= Rank.JACK)
            val gift = plain.maxByOrNull { it.points }
            return if (gift != null && (isSafe || random.nextDouble() < 0.4)) gift else cheapest
        }
        val winners = hand.filter { winningPlay(table + Play(seat, it), trump)?.player == seat }
        if (isLast) {
            winners.filter { it.suit != trump && it.points > 0 }.maxByOrNull { it.points }?.let { return it }
        }
        val isWorthATrump = points >= if (isLast) 5 else 10
        return winners.filter { it.suit != trump || isWorthATrump }.minByOrNull { it.rank }
            ?.takeIf { points > 0 } ?: cheapest
    }

    private fun isFriend(game: Game, other: Int, points: Int): Boolean {
        val caller = game.setup.caller
        val isPosing = role == Role.COVERT_PARTNER && game.completedTricks.size < 4 && points < 12
        val suspects = suspicion(game, 0.12)
        val topSuspect = suspects.indices.filter { it != seat }.maxBy { suspects[it] }
        return when {
            game.trump == null -> other != caller
            role == Role.LONE_CALLER -> false
            role == Role.CALLER -> other == topSuspect && suspects[other] > 0.4
            role == Role.DEFENDER || isPosing -> other != caller && !(other == topSuspect && suspects[other] > 0.4)
            else -> other == caller
        }
    }
}
