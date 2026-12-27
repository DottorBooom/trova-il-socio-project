package io.github.dottorbooom.trovailsocio.engine

/** The names of the players in a canonical game, by seat. */
public val CANONICAL_NAMES: List<String> = List(PLAYER_COUNT) { "G${it + 1}" }

/** Who led the first trick, corrections included; before the first card, who is expected to. */
public val Game.openingSeat: Int get() = plays.firstOrNull()?.player ?: setup.opener

/**
 * The same game with seats counted from whoever led the first trick, still clockwise, and without
 * names. The random numbers of the estimate depend on the seats. Games are therefore estimated in
 * this form, so that a PC can repeat the estimate from an export that does not tell the real seats.
 */
public fun Game.canonical(): Game {
    val opening = openingSeat
    fun seat(original: Int) = original.rotated(-opening)
    val setup = setup.copy(
        players = CANONICAL_NAMES,
        caller = seat(setup.caller),
        opener = 0,
        me = setup.me?.let(::seat),
    )
    val events = after(plays.size).events.map { event ->
        if (event is GameEvent.CardPlayed) event.copy(player = seat(checkNotNull(event.player))) else event
    }
    return Game.restore(setup, events)
}

internal fun Int.rotated(shift: Int): Int = (this + shift).mod(PLAYER_COUNT)

/** This estimate with every seat moved on by [shift]. */
internal fun PartnerEstimate.rotated(shift: Int): PartnerEstimate = copy(
    caller = caller.rotated(shift),
    holderProbabilities = holderProbabilities.indices.map { holderProbabilities[it.rotated(-shift)] },
)
