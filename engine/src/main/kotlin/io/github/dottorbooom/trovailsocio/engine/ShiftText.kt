package io.github.dottorbooom.trovailsocio.engine

import java.util.Locale

/**
 * The change for [seat] in Italian, split into its causes when both matter, for example
 * "−5,0% (−2,8% ha una carta in meno, −2,2% giocata)".
 */
public fun Shift.describeChange(players: List<String>, seat: Int): String {
    val total = signedPercent(delta)
    val isOwnPlay = play.player == seat
    if (kind == ShiftKind.CERTAINTY) return "$total (certo)"
    if (signedPercent(slotDelta) == ZERO) return if (isOwnPlay || declaredSuit != null) total else "$total (effetto indiretto)"
    // After a declaration the sentence is about the caller, so the player is always named.
    val who = if (isOwnPlay && declaredSuit == null) "" else "${players[play.player]} "
    val cause = if (declaredSuit == null) "giocata" else "dichiarazione"
    return "$total (${signedPercent(slotDelta)} ${who}ha una carta in meno, ${signedPercent(infoDelta)} $cause)"
}

private const val ZERO = "0,0%"

private fun signedPercent(value: Double): String {
    val text = "%+.1f%%".format(Locale.ITALY, value * 100)
    return if (text.drop(1) == ZERO) ZERO else text.replace('-', '−')
}
