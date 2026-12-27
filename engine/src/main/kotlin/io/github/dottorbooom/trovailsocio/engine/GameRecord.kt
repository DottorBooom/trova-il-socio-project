package io.github.dottorbooom.trovailsocio.engine

/** A game together with how it was entered, which its log alone does not tell. */
public data class GameRecord(
    val game: Game,
    /** Whether estimates are computed on the [canonical] game. False for games started before that was done. */
    val canonicalSeats: Boolean = true,
    /** Whether anything was ever undone, corrected or taken back. Unknown, and false, for games started before this was kept. */
    val hasCorrections: Boolean = false,
    /** Whether the user said they did not have the called card, and then took that back. */
    val tookBackExclusion: Boolean = false,
    /** Whether the user marked this game as a trial. */
    val isTest: Boolean = false,
    /** Random, and about this game only. */
    val id: String? = null,
    val startedAtEpochSec: Long? = null,
    /** How long each estimate took the first time, from before the first card on. May stop early. */
    val millis: List<Double> = emptyList(),
) {
    /** Like [Game.play], for whoever's turn it is. */
    public fun play(card: Card): GameRecord = moveTo(game.play(card))

    public fun declareSuit(suit: Suit): GameRecord = moveTo(game.declareSuit(suit))

    public fun correctPlayer(playIndex: Int, player: Int): GameRecord =
        moveTo(game.correctPlayer(playIndex, player)).copy(hasCorrections = true)

    public fun undo(): GameRecord {
        if (!game.canUndo) return this
        val undone = game.undo()
        // What the user said was about the card called with that suit.
        val isUndeclared = game.trump != null && undone.trump == null
        return moveTo(if (isUndeclared) undone.admitCalledCard() else undone).copy(hasCorrections = true)
    }

    public fun excludeCalledCard(): GameRecord = moveTo(game.excludeCalledCard())

    public fun admitCalledCard(): GameRecord =
        moveTo(game.admitCalledCard()).copy(hasCorrections = true, tookBackExclusion = true)

    /**
     * Whether to ask the user, right after a blind trick, if they lack the called card. Before, the
     * suit was not known; if they entered a hand, or played that card, there is nothing to ask.
     */
    public val canAskExclusion: Boolean
        get() {
            val setup = game.setup
            val isJustDeclared = setup.isFirstTrickBlind && game.trump != null && game.plays.size == PLAYER_COUNT
            return isJustDeclared && setup.me != null && setup.myHand == null && !setup.iDontHaveCalledCard &&
                game.partnerKnowledge.holder == null
        }

    /** The [timeline] of this game with the time each estimate took the first time, if that is known. */
    public fun withFirstTimes(timeline: List<TimedEstimate>): List<TimedEstimate> =
        timeline.mapIndexed { step, estimate -> millis.getOrNull(step)?.let { estimate.copy(millis = it) } ?: estimate }

    /** Forgets the times of the estimates that have to be computed again. */
    private fun moveTo(next: Game): GameRecord {
        val same = game.plays.zip(next.plays).takeWhile { (old, new) -> old == new }.size
        val valid = when {
            next.setup != game.setup || next.openingSeat != game.openingSeat -> 0
            // The declaration is part of the estimate that follows the blind trick.
            next.trump != game.trump -> minOf(same + 1, PLAYER_COUNT)
            else -> same + 1
        }
        return copy(game = next, millis = millis.take(valid))
    }
}
