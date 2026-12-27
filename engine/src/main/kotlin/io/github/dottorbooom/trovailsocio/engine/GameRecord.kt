package io.github.dottorbooom.trovailsocio.engine

/** A game together with how it was entered, which its log alone does not tell. */
public data class GameRecord(
    val game: Game,
    /** Whether estimates are computed on the [canonical] game. False for games started before that was done. */
    val canonicalSeats: Boolean = true,
    /** Whether anything was ever undone or corrected. Unknown, and false, for games started before this was kept. */
    val hasCorrections: Boolean = false,
    /** Whether the user said they did not have the called card, and then took that back. */
    val tookBackExclusion: Boolean = false,
    /** Whether the user marked this game as a trial. */
    val isTest: Boolean = false,
) {
    /** Like [Game.play], for whoever's turn it is. */
    public fun play(card: Card): GameRecord = copy(game = game.play(card))

    public fun declareSuit(suit: Suit): GameRecord = copy(game = game.declareSuit(suit))

    public fun correctPlayer(playIndex: Int, player: Int): GameRecord =
        copy(game = game.correctPlayer(playIndex, player), hasCorrections = true)

    public fun undo(): GameRecord = if (game.canUndo) copy(game = game.undo(), hasCorrections = true) else this

    public fun admitCalledCard(): GameRecord = copy(game = game.admitCalledCard(), tookBackExclusion = true)
}
