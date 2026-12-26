package io.github.dottorbooom.trovailsocio.engine

public enum class Suit { DENARI, COPPE, SPADE, BASTONI }

/** Declared from weakest to strongest, so the natural enum order is the trick-taking order. */
public enum class Rank(public val points: Int) {
    TWO(0),
    FOUR(0),
    FIVE(0),
    SIX(0),
    SEVEN(0),
    JACK(2),
    KNIGHT(3),
    KING(4),
    THREE(10),
    ACE(11),
    ;

    /** A "carico": ace or three. */
    public val isLoad: Boolean get() = points >= 10
}

public data class Card(val rank: Rank, val suit: Suit) {
    public val points: Int get() = rank.points

    /** Stable position in [DECK], from 0 to 39. */
    public val index: Int get() = suit.ordinal * Rank.entries.size + rank.ordinal

    override fun toString(): String = "$rank of $suit"

    public companion object {
        public val DECK: List<Card> = Suit.entries.flatMap { suit -> Rank.entries.map { Card(it, suit) } }
    }
}
