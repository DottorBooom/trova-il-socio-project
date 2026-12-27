package io.github.dottorbooom.trovailsocio

import io.github.dottorbooom.trovailsocio.engine.Game
import io.github.dottorbooom.trovailsocio.engine.PartnerEstimate
import io.github.dottorbooom.trovailsocio.engine.biggestShifts
import io.github.dottorbooom.trovailsocio.engine.partnerKnowledge
import java.util.Locale
import kotlin.math.roundToInt

/** Why a player has their probability: what is certain, if anything, and the plays that moved it. */
data class Explanation(val certainty: String?, val shifts: List<String>)

/** Explains the last estimate of [timeline], which must be about this game. */
fun Game.explain(timeline: List<PartnerEstimate>, seat: Int): Explanation {
    val knowledge = partnerKnowledge
    if (seat == setup.me && seat !in knowledge.possibleHolders) {
        if (setup.myHand != null) return Explanation("La carta chiamata non è nella tua mano.", emptyList())
        if (setup.iDontHaveCalledCard) return Explanation("Hai indicato di non avere la carta chiamata.", emptyList())
    }
    val certainty = when {
        knowledge.holder != seat -> null
        plays.any { it.card == calledCard } -> "Ha giocato la carta chiamata: è certo."
        setup.myHand != null && setup.me == seat -> "La carta chiamata è nella tua mano."
        else -> "Nessun altro può avere la carta chiamata."
    }
    return Explanation(certainty, biggestShifts(timeline, seat).map { it.explain(setup.players, setup.caller, seat) })
}

/** How long the last estimate took and how much it can be trusted. */
fun estimateDetails(millis: Double, estimate: PartnerEstimate): String {
    val time = if (millis < 1) "meno di 1 ms" else "${millis.roundToInt()} ms"
    val samples = estimate.samples
    val effective = estimate.effectiveSamples
    val sampling = if (samples == null || effective == null) "nessuna simulazione" else {
        "N %,d · ESS %,d".format(Locale.ITALY, samples, effective.roundToInt())
    }
    return "Ultima stima: $time · $sampling"
}
