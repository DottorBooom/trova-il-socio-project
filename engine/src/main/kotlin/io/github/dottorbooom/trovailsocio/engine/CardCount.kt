package io.github.dottorbooom.trovailsocio.engine

/** The cards nobody has played yet, including those in the user's own hand. */
public val Game.remainingCards: List<Card>
    get() {
        val played = plays.mapTo(HashSet()) { it.card }
        return Card.DECK.filter { it !in played }
    }

/** The user's cards still to be played, or null if the hand was not entered. */
public val Game.myRemainingCards: List<Card>?
    get() = setup.myHand?.let { hand -> remainingCards.filter { it in hand } }

/** The remaining trumps, or null while the suit is undeclared. */
public val Game.remainingTrumps: List<Card>?
    get() = trump?.let { suit -> remainingCards.filter { it.suit == suit } }

/** The remaining aces and threes. */
public val Game.remainingLoads: List<Card>
    get() = remainingCards.filter { it.rank.isLoad }

/** Points won by each player, by seat. A trick whose winner is still unknown is not counted. */
public val Game.pointsByPlayer: List<Int>
    get() = setup.players.indices.map { seat -> tricks.filter { it.winner == seat }.sumOf { it.points } }

/** Points of the caller's side if [holder] has the called card; [holder] may be the caller. */
public fun Game.callerSidePoints(holder: Int): Int =
    setOf(setup.caller, holder).sumOf { pointsByPlayer[it] }

/** Whether the caller's side reached the target. Null until the game is finished. */
public val Game.callerSideWon: Boolean?
    get() = partnerKnowledge.holder
        ?.takeIf { phase == GamePhase.FINISHED }
        ?.let { callerSidePoints(it) >= setup.target }
