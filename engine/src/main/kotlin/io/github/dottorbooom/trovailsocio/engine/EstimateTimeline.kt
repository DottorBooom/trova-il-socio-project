package io.github.dottorbooom.trovailsocio.engine

import kotlin.math.abs

/** What a play did to the trick. Without a leader to refer to, the player was leading. */
public enum class PlayEffect { LEADS, TAKES_FROM_CALLER, TAKES_FROM_OTHER, LEAVES_TO_CALLER, LEAVES_TO_OTHER }

/** How much one play moved the probability that a given player is the partner. */
public data class Shift(val playIndex: Int, val play: Play, val effect: PlayEffect, val isLastToPlay: Boolean, val delta: Double)

/** The estimate after each play of a game, computing only what is not known yet. */
public class EstimateTimeline(private val estimator: PartnerEstimator) {
    private val known = mutableListOf<Pair<Game, PartnerEstimate>>()

    /** Entry n is the estimate after n plays, so the last one is about [game] as it is now. */
    @Synchronized
    public fun update(game: Game): List<PartnerEstimate> {
        val moments = (0..game.plays.size).map(game::after)
        val reusable = known.zip(moments).takeWhile { (entry, moment) -> entry.first == moment }.size
        known.subList(reusable, known.size).clear()
        moments.drop(reusable).mapTo(known) { it to estimator.estimate(it) }
        return known.map { it.second }
    }
}

/** This game as it was after its first [playCount] cards, corrections included. */
private fun Game.after(playCount: Int): Game {
    val events = plays.take(playCount).map<Play, GameEvent> { GameEvent.CardPlayed(it.card, it.player) }.toMutableList()
    val suit = trump
    if (setup.isFirstTrickBlind && suit != null && playCount >= PLAYER_COUNT) {
        events.add(PLAYER_COUNT, GameEvent.SuitDeclared(suit))
    }
    return Game.restore(setup, events)
}

/** The plays that moved the most the probability of [seat], given the [timeline] of this game. */
public fun Game.biggestShifts(timeline: List<PartnerEstimate>, seat: Int, limit: Int = 3, minimum: Double = 0.01): List<Shift> =
    plays.indices
        .map { index ->
            val delta = timeline[index + 1].holderProbabilities[seat] - timeline[index].holderProbabilities[seat]
            shift(index, delta)
        }
        .filter { abs(it.delta) >= minimum }
        .sortedByDescending { abs(it.delta) }
        .take(limit)

private fun Game.shift(playIndex: Int, delta: Double): Shift {
    val trick = tricks[playIndex / PLAYER_COUNT]
    val position = playIndex % PLAYER_COUNT
    val leader = winningPlay(trick.plays.take(position), trump)
    val takes = winningPlay(trick.plays.take(position + 1), trump) == trick.plays[position]
    val isCallerLeading = leader?.player == setup.caller
    val effect = when {
        leader == null -> PlayEffect.LEADS
        takes -> if (isCallerLeading) PlayEffect.TAKES_FROM_CALLER else PlayEffect.TAKES_FROM_OTHER
        else -> if (isCallerLeading) PlayEffect.LEAVES_TO_CALLER else PlayEffect.LEAVES_TO_OTHER
    }
    return Shift(playIndex, trick.plays[position], effect, position == PLAYER_COUNT - 1, delta)
}
