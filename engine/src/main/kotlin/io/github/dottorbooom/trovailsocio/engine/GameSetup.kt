package io.github.dottorbooom.trovailsocio.engine

public const val PLAYER_COUNT: Int = 5
public const val HAND_SIZE: Int = 8
public const val TOTAL_POINTS: Int = 120
public const val DEFAULT_TARGET: Int = 61

public enum class PlayDirection { CLOCKWISE, COUNTERCLOCKWISE }

/** When the first trick is played before the caller declares the trump suit. */
public enum class BlindFirstTrick {
    NEVER,

    /** Only when the two was called with a target of at least [GameRules.blindMinTarget]. */
    HIGH_BID_ON_TWO,
    ALWAYS,
}

/** Everything that changes from table to table. */
public data class GameRules(
    val direction: PlayDirection = PlayDirection.COUNTERCLOCKWISE,
    val blindFirstTrick: BlindFirstTrick = BlindFirstTrick.HIGH_BID_ON_TWO,
    val blindMinTarget: Int = 70,
    /** Whether the suit declared after a blind first trick counts as trump in that trick too. */
    val trumpCountsInBlindTrick: Boolean = true,
    /** Whether the auction must go down to the two before the target can be raised. */
    val raiseOnlyOnTwo: Boolean = true,
) {
    /** Whether, with this call, the first trick is played before the trump suit is declared. */
    public fun isFirstTrickBlind(calledRank: Rank?, target: Int): Boolean = when (blindFirstTrick) {
        BlindFirstTrick.NEVER -> false
        BlindFirstTrick.HIGH_BID_ON_TWO -> calledRank == Rank.TWO && target >= blindMinTarget
        BlindFirstTrick.ALWAYS -> true
    }
}

/**
 * What is known before the first card is played.
 *
 * [players] are listed clockwise around the table, as seen from above; players are then identified
 * by their index in this list. [me] is null for a pure observer and [myHand] is null when the user
 * did not enter it. [calledSuit] must be null exactly when the first trick is blind.
 *
 * With [iDontHaveCalledCard] the user, without entering a hand, rules themselves out as the holder
 * of the called card.
 */
public data class GameSetup(
    val players: List<String>,
    val caller: Int,
    val calledRank: Rank,
    val calledSuit: Suit?,
    val opener: Int,
    val target: Int = DEFAULT_TARGET,
    val me: Int? = null,
    val myHand: Set<Card>? = null,
    val rules: GameRules = GameRules(),
    val iDontHaveCalledCard: Boolean = false,
) {
    /** Whether the first trick is played before the trump suit is declared. */
    val isFirstTrickBlind: Boolean = rules.isFirstTrickBlind(calledRank, target)

    init {
        require(players.size == PLAYER_COUNT) { "Exactly $PLAYER_COUNT players are needed" }
        require(caller in players.indices) { "Invalid caller: $caller" }
        require(opener in players.indices) { "Invalid opener: $opener" }
        require(me == null || me in players.indices) { "Invalid user seat: $me" }
        require(target in DEFAULT_TARGET..TOTAL_POINTS) { "Invalid target: $target" }
        require(target == DEFAULT_TARGET || calledRank == Rank.TWO || !rules.raiseOnlyOnTwo) {
            "The target can be raised only when the two is called"
        }
        require(myHand == null || me != null) { "An observer has no hand" }
        require(!iDontHaveCalledCard || (me != null && myHand == null)) { "Only a user without a hand can rule themselves out" }
        require(myHand == null || myHand.size == HAND_SIZE) { "A hand has $HAND_SIZE cards" }
        require((calledSuit == null) == isFirstTrickBlind) {
            "The suit must be left undeclared if, and only if, the first trick is blind"
        }
    }

    /** All the seats in playing order, starting from [first]. */
    public fun turnOrderFrom(first: Int): List<Int> {
        val step = if (rules.direction == PlayDirection.CLOCKWISE) 1 else PLAYER_COUNT - 1
        return List(PLAYER_COUNT) { (first + it * step) % PLAYER_COUNT }
    }
}
