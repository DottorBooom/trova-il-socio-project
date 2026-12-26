package io.github.dottorbooom.trovailsocio.engine

/**
 * What is certain about the called card, with no estimate involved.
 *
 * [possibleHolders] are the players who may have been dealt it. The caller is one of them, since
 * callers may call a card of their own and play alone against four.
 */
public data class PartnerKnowledge(val caller: Int, val possibleHolders: Set<Int>) {
    /** Who was dealt the called card, if certain. */
    public val holder: Int? get() = possibleHolders.singleOrNull()

    /** The secret partner, if certain. Null also when the caller plays alone. */
    public val partner: Int? get() = holder?.takeIf { it != caller }

    public val isCallerAlone: Boolean get() = holder == caller
}

public val Game.partnerKnowledge: PartnerKnowledge
    get() {
        val possibleCards = calledCard?.let(::listOf) ?: Suit.entries.map { Card(setup.calledRank, it) }
        return PartnerKnowledge(setup.caller, possibleCards.flatMapTo(sortedSetOf()) { possibleHolders(it) })
    }

private fun Game.possibleHolders(card: Card): List<Int> {
    plays.find { it.card == card }?.let { play ->
        // Before the declaration, a card of the user's that they say is not the called one.
        val isRuledOut = trump == null && setup.iDontHaveCalledCard && play.player == setup.me
        return if (isRuledOut) emptyList() else listOf(play.player)
    }
    val myHand = setup.myHand
    if (myHand != null && card in myHand) return listOfNotNull(setup.me)
    return setup.players.indices.filter { seat ->
        val hasCardsLeft = plays.count { it.player == seat } < HAND_SIZE
        val isMeWithoutIt = seat == setup.me && (myHand != null || setup.iDontHaveCalledCard)
        hasCardsLeft && !isMeWithoutIt
    }
}
