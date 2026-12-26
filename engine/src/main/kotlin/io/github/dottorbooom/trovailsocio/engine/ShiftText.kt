package io.github.dottorbooom.trovailsocio.engine

import java.util.Locale

/**
 * The change for [seat] in Italian, split into its causes when both matter, for example
 * "-5,0% (-2,8% ha una carta in meno, -2,2% giocata)".
 */
public fun Shift.describeChange(players: List<String>, seat: Int): String {
    val total = signedPercent(delta)
    if (kind == ShiftKind.CERTAINTY) return "$total (certo)"
    if (signedPercent(slotDelta) in ZEROS) return total
    val who = if (play.player == seat) "" else "${players[play.player]} "
    return "$total (${signedPercent(slotDelta)} ${who}ha una carta in meno, ${signedPercent(infoDelta)} giocata)"
}

private val ZEROS = setOf("+0,0%", "-0,0%")

private fun signedPercent(value: Double) = "%+.1f%%".format(Locale.ITALY, value * 100)
