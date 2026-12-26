package io.github.dottorbooom.trovailsocio.engine

/** A card on the table. [player] is a seat index, from 0 to 4. */
public data class Play(val player: Int, val card: Card)

/**
 * A trick, complete or in progress.
 *
 * [winner] is null until the trick is complete. It also stays null for a complete blind first
 * trick whose outcome depends on a trump suit that has not been declared yet.
 */
public data class Trick(val opener: Int, val plays: List<Play>, val winner: Int?) {
    public val points: Int get() = plays.sumOf { it.card.points }
    public val isComplete: Boolean get() = plays.size == PLAYER_COUNT
}

/**
 * The play currently winning: the highest trump or, without trumps, the highest card of the suit
 * that was led. Returns null if there are no plays.
 */
public fun winningPlay(plays: List<Play>, trump: Suit?): Play? =
    plays.reduceOrNull { best, next -> if (next.card.beats(best.card, trump)) next else best }

/** Whether this card, played later, takes the trick from [best], the card winning so far. */
private fun Card.beats(best: Card, trump: Suit?): Boolean =
    if (suit == best.suit) rank > best.rank else suit == trump
