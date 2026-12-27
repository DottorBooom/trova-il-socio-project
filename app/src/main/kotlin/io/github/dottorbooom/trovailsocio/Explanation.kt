package io.github.dottorbooom.trovailsocio

import io.github.dottorbooom.trovailsocio.engine.Game
import io.github.dottorbooom.trovailsocio.engine.PartnerEstimate
import io.github.dottorbooom.trovailsocio.engine.biggestShifts
import io.github.dottorbooom.trovailsocio.engine.partnerKnowledge
import kotlin.math.roundToInt

/** Why a player has their probability: what is certain, if anything, and the plays that moved it. */
data class Explanation(val certainty: String?, val shifts: List<String>)

/** Explains the last estimate of [timeline], which must be about this game. */
fun Texts.explain(game: Game, timeline: List<PartnerEstimate>, seat: Int): Explanation {
    val setup = game.setup
    val knowledge = game.partnerKnowledge
    if (seat == setup.me && seat !in knowledge.possibleHolders) {
        if (setup.myHand != null) return Explanation(this(R.string.certain_not_in_hand), emptyList())
        if (setup.iDontHaveCalledCard) return Explanation(this(R.string.certain_i_lack_it), emptyList())
    }
    val certainty = when {
        knowledge.holder != seat -> null
        game.plays.any { it.card == game.calledCard } -> R.string.certain_played
        setup.myHand != null && setup.me == seat -> R.string.certain_in_hand
        else -> R.string.certain_nobody_else
    }
    return Explanation(certainty?.let { this(it) }, game.biggestShifts(timeline, seat).map { explain(it, setup.players, setup.caller, seat) })
}

/** How long the last estimate took and how much it can be trusted. */
fun Texts.estimateDetails(millis: Double, estimate: PartnerEstimate): String {
    val time = if (millis < 1) this(R.string.time_under_1_ms) else this(R.string.time_ms, millis.roundToInt())
    val samples = estimate.samples
    val effective = estimate.effectiveSamples
    val sampling = if (samples == null || effective == null) this(R.string.not_sampled) else {
        this(R.string.sampled, samples, effective.roundToInt())
    }
    return this(R.string.last_estimate, time, sampling)
}
