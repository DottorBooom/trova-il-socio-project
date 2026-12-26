package io.github.dottorbooom.trovailsocio.engine

import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal val NAMES = listOf("Anna", "Bruno", "Carla", "Dario", "Elena")

/** Clockwise, so that in tests the turn simply goes 0, 1, 2, 3, 4. */
internal val CLOCKWISE = GameRules(direction = PlayDirection.CLOCKWISE)

internal fun setup(
    caller: Int = 0,
    calledRank: Rank = Rank.THREE,
    calledSuit: Suit? = Suit.COPPE,
    opener: Int = 0,
    target: Int = DEFAULT_TARGET,
    me: Int? = null,
    myHand: Set<Card>? = null,
    rules: GameRules = CLOCKWISE,
) = GameSetup(NAMES, caller, calledRank, calledSuit, opener, target, me, myHand, rules)

internal fun blindSetup(rules: GameRules = CLOCKWISE, me: Int? = null, myHand: Set<Card>? = null) =
    setup(calledRank = Rank.TWO, calledSuit = null, target = 70, me = me, myHand = myHand, rules = rules)

/** Parses compact card names such as "AD 3C KS HB JD 7C": rank, then the initial of the suit. */
internal fun cards(text: String): List<Card> = text.split(" ").map { name ->
    val rank = when (name[0]) {
        'A' -> Rank.ACE
        '3' -> Rank.THREE
        'K' -> Rank.KING
        'H' -> Rank.KNIGHT
        'J' -> Rank.JACK
        '7' -> Rank.SEVEN
        '6' -> Rank.SIX
        '5' -> Rank.FIVE
        '4' -> Rank.FOUR
        '2' -> Rank.TWO
        else -> error("Unknown rank in $name")
    }
    Card(rank, Suit.entries.single { it.name[0] == name[1] })
}

internal fun card(text: String): Card = cards(text).single()

internal fun Game.playAll(text: String): Game = cards(text).fold(this) { game, card -> game.play(card) }

internal fun deal(random: Random): List<Set<Card>> =
    Card.DECK.shuffled(random).chunked(HAND_SIZE).map { it.toSet() }

/** Plays random cards from [hands] until the game is over, returning every intermediate game. */
internal fun playOut(start: Game, hands: List<Set<Card>>, suit: Suit, random: Random): List<Game> =
    generateSequence(start) { game ->
        when (game.phase) {
            GamePhase.FINISHED -> null
            GamePhase.AWAITING_SUIT -> game.declareSuit(suit)
            GamePhase.PLAYING -> {
                val played = game.plays.map { it.card }.toSet()
                game.play((hands[game.currentPlayer!!] - played).random(random))
            }
        }
    }.toList()

internal fun assertIllegal(reason: IllegalMove, block: () -> Unit) {
    assertEquals(reason, assertFailsWith<IllegalMoveException> { block() }.reason)
}
