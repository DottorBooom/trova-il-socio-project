package io.github.dottorbooom.trovailsocio.engine

/** An entry of the game log. The log and the setup are all that is needed to restore a game. */
public sealed interface GameEvent {
    /** A card was played. A null [player] means whoever's turn it was. */
    public data class CardPlayed(val card: Card, val player: Int? = null) : GameEvent

    /** The caller declared the trump suit after a blind first trick. */
    public data class SuitDeclared(val suit: Suit) : GameEvent

    /** The [playIndex]-th card of the game was actually played by [player]. */
    public data class PlayerCorrected(val playIndex: Int, val player: Int) : GameEvent
}

public enum class IllegalMove {
    CARD_ALREADY_PLAYED,
    PLAYER_ALREADY_IN_TRICK,
    CARD_NOT_IN_MY_HAND,
    CARD_IS_IN_MY_HAND,
    SUIT_NOT_DECLARED,
    SUIT_DECLARATION_NOT_EXPECTED,
    GAME_FINISHED,
    NO_SUCH_PLAY,
    NO_SUCH_PLAYER,

    /** The user would have the called card, which they said they do not have. */
    CALLED_CARD_RULED_OUT,
}

public class IllegalMoveException(public val reason: IllegalMove) : IllegalArgumentException(reason.name)

public enum class GamePhase { PLAYING, AWAITING_SUIT, FINISHED }

/**
 * An immutable game: every operation returns a new one, or throws [IllegalMoveException].
 *
 * The state is always rebuilt from the whole log. Players assigned automatically are therefore
 * worked out again when a correction changes who played, or who won, earlier on.
 */
public class Game private constructor(public val setup: GameSetup, public val events: List<GameEvent>) {

    /** The declared trump suit, or null while it is still unknown. */
    public val trump: Suit?

    /** All the tricks started so far; only the last one can be incomplete. */
    public val tricks: List<Trick>

    public val phase: GamePhase

    /** Who plays next, or null if no card can be played now. */
    public val currentPlayer: Int?

    init {
        val corrections = events.filterIsInstance<GameEvent.PlayerCorrected>().associate { it.playIndex to it.player }
        val cards = events.filterIsInstance<GameEvent.CardPlayed>()
        corrections.forEach { (index, player) ->
            check(index in cards.indices, IllegalMove.NO_SUCH_PLAY)
            check(player in setup.players.indices, IllegalMove.NO_SUCH_PLAYER)
        }

        var suit = setup.calledSuit
        val done = mutableListOf<Trick>()
        var opener = setup.opener
        var plays = listOf<Play>()
        val seen = mutableSetOf<Card>()
        var playIndex = 0

        for (event in events) {
            when (event) {
                is GameEvent.PlayerCorrected -> Unit

                is GameEvent.SuitDeclared -> {
                    check(suit == null && done.size == 1, IllegalMove.SUIT_DECLARATION_NOT_EXPECTED)
                    suit = event.suit
                    done[0] = finishTrick(0, done[0].opener, done[0].plays, suit)
                    opener = checkNotNull(done[0].winner)
                }

                is GameEvent.CardPlayed -> {
                    check(done.size < HAND_SIZE, IllegalMove.GAME_FINISHED)
                    check(suit != null || done.isEmpty(), IllegalMove.SUIT_NOT_DECLARED)
                    check(seen.add(event.card), IllegalMove.CARD_ALREADY_PLAYED)
                    val player = corrections[playIndex] ?: event.player ?: nextPlayer(opener, plays)
                    checkPlayer(player, event.card, plays)
                    if (plays.isEmpty()) opener = player
                    plays = plays + Play(player, event.card)
                    playIndex++
                    if (plays.size == PLAYER_COUNT) {
                        val trick = finishTrick(done.size, opener, plays, suit)
                        done += trick
                        plays = emptyList()
                        trick.winner?.let { opener = it }
                    }
                }
            }
        }

        trump = suit
        tricks = if (plays.isEmpty()) done.toList() else done + Trick(opener, plays, winner = null)
        phase = when {
            done.size == HAND_SIZE -> GamePhase.FINISHED
            suit == null && done.isNotEmpty() -> GamePhase.AWAITING_SUIT
            else -> GamePhase.PLAYING
        }
        currentPlayer = if (phase == GamePhase.PLAYING) nextPlayer(opener, plays) else null
        // Not only by playing it: it may also be the last card left, with only the user still to play.
        check(!setup.iDontHaveCalledCard || partnerKnowledge.possibleHolders.isNotEmpty(), IllegalMove.CALLED_CARD_RULED_OUT)
    }

    public val completedTricks: List<Trick> get() = tricks.filter { it.isComplete }

    /** The trick in progress, or null between tricks. */
    public val currentTrick: Trick? get() = tricks.lastOrNull()?.takeUnless { it.isComplete }

    /**
     * The play winning the trick in progress. It is null between tricks, and also during a blind
     * trick in which the suit still to be declared will count as trump.
     */
    public val currentLeader: Play?
        get() = currentTrick
            ?.takeUnless { trump == null && setup.rules.trumpCountsInBlindTrick }
            ?.let { winningPlay(it.plays, trumpOfTrick(tricks.lastIndex, trump)) }

    /** The card that identifies the partner, or null while the suit is undeclared. */
    public val calledCard: Card? get() = trump?.let { Card(setup.calledRank, it) }

    public val plays: List<Play> get() = tricks.flatMap { it.plays }

    /** Records [card] for the player whose turn it is, or for [player] if given. */
    public fun play(card: Card, player: Int? = null): Game = with(GameEvent.CardPlayed(card, player))

    public fun declareSuit(suit: Suit): Game = with(GameEvent.SuitDeclared(suit))

    /** Changes who played the [playIndex]-th card of the game, counting from 0. */
    public fun correctPlayer(playIndex: Int, player: Int): Game = with(GameEvent.PlayerCorrected(playIndex, player))

    /** The same game for a user who says they do not have the called card. */
    public fun excludeCalledCard(): Game = Game(setup.copy(iDontHaveCalledCard = true), events)

    /** The same game for a user who takes back not having the called card. */
    public fun admitCalledCard(): Game = Game(setup.copy(iDontHaveCalledCard = false), events)

    public val canUndo: Boolean get() = events.isNotEmpty()

    /** Reverts the last operation, whatever it was. Does nothing at the start of the game. */
    public fun undo(): Game = Game(setup, events.dropLast(1))

    private fun with(event: GameEvent) = Game(setup, events + event)

    private fun nextPlayer(opener: Int, plays: List<Play>): Int =
        setup.turnOrderFrom(opener).first { seat -> plays.none { it.player == seat } }

    private fun checkPlayer(player: Int, card: Card, plays: List<Play>) {
        check(player in setup.players.indices, IllegalMove.NO_SUCH_PLAYER)
        check(plays.none { it.player == player }, IllegalMove.PLAYER_ALREADY_IN_TRICK)
        val myHand = setup.myHand ?: return
        if (player == setup.me) {
            check(card in myHand, IllegalMove.CARD_NOT_IN_MY_HAND)
        } else {
            check(card !in myHand, IllegalMove.CARD_IS_IN_MY_HAND)
        }
    }

    private fun trumpOfTrick(index: Int, declared: Suit?): Suit? {
        val ignoresTrump = index == 0 && setup.isFirstTrickBlind && !setup.rules.trumpCountsInBlindTrick
        return if (ignoresTrump) null else declared
    }

    private fun finishTrick(index: Int, opener: Int, plays: List<Play>, declared: Suit?): Trick {
        val isPending = declared == null && setup.rules.trumpCountsInBlindTrick
        val winner = if (isPending) null else winningPlay(plays, trumpOfTrick(index, declared))?.player
        return Trick(opener, plays, winner)
    }

    private fun check(condition: Boolean, reason: IllegalMove) {
        if (!condition) throw IllegalMoveException(reason)
    }

    override fun equals(other: Any?): Boolean = other is Game && other.setup == setup && other.events == events

    override fun hashCode(): Int = 31 * setup.hashCode() + events.hashCode()

    override fun toString(): String = "Game(setup=$setup, events=$events)"

    public companion object {
        public fun start(setup: GameSetup): Game = Game(setup, emptyList())

        /** Rebuilds a saved game, checking that every step of it is legal. */
        public fun restore(setup: GameSetup, events: List<GameEvent>): Game =
            events.fold(start(setup)) { game, event -> game.with(event) }
    }
}
