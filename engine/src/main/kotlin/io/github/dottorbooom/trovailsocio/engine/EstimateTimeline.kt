package io.github.dottorbooom.trovailsocio.engine

import kotlin.math.abs

/** What a play did to the trick. Without a leader to refer to, the player was leading. */
public enum class PlayEffect { LEADS, TAKES_FROM_CALLER, TAKES_FROM_OTHER, LEAVES_TO_CALLER, LEAVES_TO_OTHER }

/** Whether a play is evidence to be weighed, or settles who has the called card. */
public enum class ShiftKind { EVIDENCE, CERTAINTY }

/**
 * How much one play moved the probability that a given player is the partner.
 *
 * [delta] is the sum of [slotDelta], due only to the player having one card less in which the
 * called one may hide, and of [infoDelta], due to what the choice of the card suggests.
 *
 * In a trick that [isBlind] nobody knew the trump yet. Its last play has a [declaredSuit], once
 * known: the change then includes, and is mostly due to, the declaration that followed.
 */
public data class Shift(
    val playIndex: Int,
    val play: Play,
    val effect: PlayEffect,
    val isLastToPlay: Boolean,
    val delta: Double,
    val slotDelta: Double,
    val infoDelta: Double,
    val kind: ShiftKind,
    val isBlind: Boolean = false,
    val declaredSuit: Suit? = null,
)

/** An estimate and how long it took to work it out. */
public data class TimedEstimate(public val estimate: PartnerEstimate, public val millis: Double)

/**
 * The estimate after each play of a game, computing only what is not known yet.
 *
 * With [canonicalSeats] the estimator is given the [canonical] game. If a correction changes who led
 * the first trick, everything is therefore computed again. The results are always about the seats
 * of the game passed.
 */
public class EstimateTimeline(private val estimator: PartnerEstimator, private val canonicalSeats: Boolean = false) {
    private val known = mutableListOf<Pair<Game, TimedEstimate>>()

    /** Entry n is the estimate after n plays, so the last one is about [game] as it is now. */
    public fun update(game: Game): List<PartnerEstimate> = updateTimed(game).map { it.estimate }

    /** Like [update]; estimates that were already known keep the time they took back then. */
    @Synchronized
    public fun updateTimed(game: Game): List<TimedEstimate> {
        val estimated = if (canonicalSeats) game.canonical() else game
        val moments = (0..game.plays.size).map(estimated::after)
        val reusable = known.zip(moments).takeWhile { (entry, moment) -> entry.first == moment }.size
        known.subList(reusable, known.size).clear()
        moments.drop(reusable).mapTo(known) { moment ->
            val start = System.nanoTime()
            val estimate = estimator.estimate(moment)
            moment to TimedEstimate(estimate, (System.nanoTime() - start) / 1e6)
        }
        val timeline = known.map { it.second }
        if (!canonicalSeats) return timeline
        return timeline.map { it.copy(estimate = it.estimate.rotated(game.openingSeat)) }
    }
}

/** This game as it was after its first [playCount] cards, corrections included. */
internal fun Game.after(playCount: Int): Game {
    val events = plays.take(playCount).map<Play, GameEvent> { GameEvent.CardPlayed(it.card, it.player) }.toMutableList()
    val suit = trump
    if (setup.isFirstTrickBlind && suit != null && playCount >= PLAYER_COUNT) {
        events.add(PLAYER_COUNT, GameEvent.SuitDeclared(suit))
    }
    return Game.restore(setup, events)
}

/**
 * The plays that say the most about [seat], given the [timeline] of this game: first the one that
 * settles the matter, if any, then those with an [Shift.infoDelta] of at least [minimum].
 */
public fun Game.biggestShifts(timeline: List<PartnerEstimate>, seat: Int, limit: Int = 3, minimum: Double = 0.015): List<Shift> =
    shifts(timeline, seat)
        .filter { abs(it.infoDelta) >= minimum }
        .sortedWith(compareByDescending<Shift> { it.kind }.thenByDescending { abs(it.infoDelta) })
        .take(limit)

/** The effect of every play on the probability of [seat]. */
public fun Game.shifts(timeline: List<PartnerEstimate>, seat: Int): List<Shift> = plays.indices.map { index ->
    val before = timeline[index].holderProbabilities
    val after = timeline[index + 1].holderProbabilities
    val isSettled = after.max() == 1.0 && before.max() < 1.0
    val bySlots = if (isSettled) before[seat] else afterLosingCard(before, index)[seat]
    val trick = tricks[index / PLAYER_COUNT]
    val position = index % PLAYER_COUNT
    val isBlind = setup.isFirstTrickBlind && index < PLAYER_COUNT
    Shift(
        playIndex = index,
        play = trick.plays[position],
        effect = effect(trick, position),
        isLastToPlay = position == PLAYER_COUNT - 1,
        delta = after[seat] - before[seat],
        slotDelta = bySlots - before[seat],
        infoDelta = after[seat] - bySlots,
        kind = if (isSettled) ShiftKind.CERTAINTY else ShiftKind.EVIDENCE,
        isBlind = isBlind,
        declaredSuit = trump.takeIf { isBlind && position == PLAYER_COUNT - 1 },
    )
}

/** What [before] becomes if all that matters is that who made the play has one unknown card less. */
private fun Game.afterLosingCard(before: List<Double>, playIndex: Int): List<Double> {
    val player = plays[playIndex].player
    // The cards of a known hand are not places where the called one may hide.
    if (setup.myHand != null && player == setup.me) return before
    val cards = HAND_SIZE - plays.take(playIndex).count { it.player == player }
    val weights = before.mapIndexed { seat, p -> if (seat == player) p * (cards - 1) / cards else p }
    val total = weights.sum()
    return if (total > 0) weights.map { it / total } else before
}

private fun Game.effect(trick: Trick, position: Int): PlayEffect {
    val leader = winningPlay(trick.plays.take(position), trump)
    val takes = winningPlay(trick.plays.take(position + 1), trump) == trick.plays[position]
    val isCallerLeading = leader?.player == setup.caller
    return when {
        leader == null -> PlayEffect.LEADS
        takes -> if (isCallerLeading) PlayEffect.TAKES_FROM_CALLER else PlayEffect.TAKES_FROM_OTHER
        else -> if (isCallerLeading) PlayEffect.LEAVES_TO_CALLER else PlayEffect.LEAVES_TO_OTHER
    }
}
