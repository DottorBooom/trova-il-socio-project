package io.github.dottorbooom.trovailsocio.engine

import kotlin.math.exp
import kotlin.math.pow

/** How a player is choosing cards. The partner has two styles, open and covert. */
internal enum class Role { CALLER, LONE_CALLER, OPEN_PARTNER, COVERT_PARTNER, DEFENDER }

private const val DECK_SIZE = 40

/** Below this, a sum of probabilities is only rounding noise. */
private const val MIN_TOTAL = 1e-12
private val POINTS = IntArray(DECK_SIZE) { Card.DECK[it].points }

internal fun bit(cardIndex: Int): Long = 1L shl cardIndex

internal inline fun forEachCard(cards: Long, action: (Int) -> Unit) {
    var left = cards
    while (left != 0L) {
        action(java.lang.Long.numberOfTrailingZeros(left))
        left = left and (left - 1)
    }
}

/**
 * The public situation in which one card is played, digested so that many possible hands can be
 * evaluated quickly. Sets of cards are bit masks over [Card.index].
 */
internal class PlayContext(
    /** Cards played before this one. */
    val played: Long,
    /** Card winning the trick, or -1 when leading. */
    val bestCard: Int,
    val tablePoints: Int,
    /** How many cards are in the hands of the other players. */
    val unseenCount: Int,
    /** Points of the cards not played yet, those of this player included. */
    val pointsLeft: Int,
    /** How many players come after this one. */
    val laterCount: Int,
    /** For each number of unseen cards able to beat a card, the chance that it holds until the end. */
    val holdChance: DoubleArray,
    /** What giving up each card costs in this trick. */
    val costs: DoubleArray,
    /** By role. */
    val views: Array<RoleView>,
)

/** The situation as seen in one role. */
internal class RoleView(
    /** From -1 (certain opponent) to 1 (certain teammate), for whoever is winning. */
    val leaderAffinity: Double,
    /** The average affinity of the players still to play. */
    val laterAffinity: Double,
    /**
     * How many average cards' worth of points the players still to play add, all together, when the
     * trick is sure to go to the current leader, or to this player.
     */
    val loadForLeader: Double,
    val loadForMe: Double,
    /** Extra cost of the called card, which reveals who plays it. */
    val revealCost: Double,
)

/**
 * The model of how people play: each card gets a score made of the points it is expected to move
 * towards the player's own side, minus the cost of giving that card up. Scores become
 * probabilities through a softmax, mixed with a small share of random plays.
 */
internal class PlayPolicy(private val config: PolicyConfig, trump: Suit, private val calledCard: Int, private val caller: Int) {
    /** For each card, those that beat it. */
    private val beaters = LongArray(DECK_SIZE)
    private val baseCosts = DoubleArray(DECK_SIZE)
    private val pointWeights = DoubleArray(Role.entries.size)

    init {
        for (card in Card.DECK) {
            beaters[card.index] = Card.DECK
                .filter { winningPlay(listOf(Play(0, card), Play(1, it)), trump)?.player == 1 }
                .fold(0L) { mask, other -> mask or bit(other.index) }
            baseCosts[card.index] = when {
                card.suit == trump -> config.trumpCost + config.trumpRankCost * card.rank.ordinal
                card.rank.isLoad -> config.loadCost
                else -> config.figurePointCost * card.points
            }
        }
        for (role in Role.entries) {
            pointWeights[role.ordinal] = when (role) {
                Role.CALLER, Role.LONE_CALLER -> config.callerPoints
                Role.OPEN_PARTNER, Role.COVERT_PARTNER -> config.partnerPoints
                Role.DEFENDER -> config.defenderPoints
            }
        }
    }

    /**
     * Describes the situation of [player], about to play after the cards in [trick].
     * [belief] is what the table thinks: the probability that each seat has the called card.
     */
    fun context(player: Int, trick: List<Play>, trickIndex: Int, played: Long, belief: DoubleArray): PlayContext {
        val tablePoints = trick.sumOf { it.card.points }
        val leader = trick.reduceOrNull { best, next -> if (beaters[best.card.index] and bit(next.card.index) != 0L) next else best }
        val later = (0 until PLAYER_COUNT).filter { seat -> seat != player && trick.none { it.player == seat } }
        val handSize = HAND_SIZE - trickIndex
        val unseen = DECK_SIZE - java.lang.Long.bitCount(played) - handSize
        var pointsLeft = TOTAL_POINTS
        forEachCard(played) { pointsLeft -= POINTS[it] }
        val progress = trickIndex / (HAND_SIZE - 1.0)
        val costScale = if (config.costDecay <= 0) 1.0 else (1 - progress).pow(config.costDecay)
        val bluff = bluff(progress, tablePoints)
        return PlayContext(
            played = played,
            bestCard = leader?.card?.index ?: -1,
            tablePoints = tablePoints,
            unseenCount = unseen,
            pointsLeft = pointsLeft,
            laterCount = later.size,
            holdChance = DoubleArray(DECK_SIZE + 1) { count -> holdChance(count, unseen, handSize, later.size) },
            costs = DoubleArray(DECK_SIZE) { baseCosts[it] * costScale },
            views = Array(Role.entries.size) { role ->
                view(Role.entries[role], player, leader?.player ?: player, later, belief, bluff, config.revealCost * (1 - progress))
            },
        )
    }

    /** The chance that nobody among [laterCount] players beats a card that [beaterCount] unseen ones can beat. */
    private fun holdChance(beaterCount: Int, unseen: Int, handSize: Int, laterCount: Int): Double {
        if (laterCount == 0) return 1.0
        val missing = 1 - (beaterCount.toDouble() / unseen).coerceAtMost(1.0)
        return (1 - config.contest * (1 - missing.pow(handSize))).pow(laterCount)
    }

    /** How much a covert partner is posing as a defender, from 0 to 1. */
    private fun bluff(progress: Double, tablePoints: Int): Double {
        val strength = config.covertFirst + (config.covertLast - config.covertFirst) * progress
        return strength * (1 - tablePoints / config.covertStopPoints).coerceAtLeast(0.0)
    }

    private fun view(
        role: Role,
        player: Int,
        leader: Int,
        later: List<Int>,
        belief: DoubleArray,
        bluff: Double,
        revealCost: Double,
    ): RoleView {
        val partner = partnerChances(role, player, belief)
        // Covert partners know who is who, but partly value tricks as a defender would.
        val pose = if (role == Role.COVERT_PARTNER) partnerChances(Role.DEFENDER, player, belief) else partner
        fun mine(other: Int) = if (role != Role.COVERT_PARTNER) affinity(player, other, partner) else {
            bluff * affinity(player, other, pose) + (1 - bluff) * affinity(player, other, partner)
        }
        // Teammates of the winner give points to the trick, opponents do not.
        fun load(winner: Int) = later.sumOf {
            val friendship = (1 + affinity(winner, it, partner)) / 2
            friendship * config.friendLoad + (1 - friendship) * config.enemyDump
        }
        return RoleView(
            leaderAffinity = mine(leader),
            laterAffinity = if (later.isEmpty()) 0.0 else later.sumOf(::mine) / later.size,
            loadForLeader = load(leader),
            loadForMe = load(player),
            revealCost = revealCost * when (role) {
                Role.OPEN_PARTNER -> config.revealOpenFactor
                Role.COVERT_PARTNER -> 1.0
                Role.LONE_CALLER -> config.revealLoneFactor
                // These never have the called card.
                Role.CALLER, Role.DEFENDER -> 0.0
            },
        )
    }

    /** For each seat, the chance of being the secret partner according to [player] in a given [role]. */
    private fun partnerChances(role: Role, player: Int, belief: DoubleArray): DoubleArray {
        if (role == Role.LONE_CALLER) return DoubleArray(PLAYER_COUNT)
        if (role == Role.OPEN_PARTNER || role == Role.COVERT_PARTNER) {
            return DoubleArray(PLAYER_COUNT) { if (it == player) 1.0 else 0.0 }
        }
        // Players know that they do not have the called card. So callers know they are not alone,
        // while for defenders the caller may still be: that chance stays in the total.
        val total = belief.indices.sumOf { if (it == player) 0.0 else belief[it] }
        val candidates = belief.indices.count { it != player && it != caller }
        return DoubleArray(PLAYER_COUNT) {
            when {
                it == player || it == caller -> 0.0
                total > MIN_TOTAL -> belief[it] / total
                else -> 1.0 / candidates
            }
        }
    }

    /** From -1 (certain opponents) to 1 (certain teammates), given the chances of being the [partner]. */
    private fun affinity(a: Int, b: Int, partner: DoubleArray): Double = when {
        a == b -> 1.0
        a == caller -> 2 * partner[b] - 1
        b == caller -> 2 * partner[a] - 1
        // Both are defenders, unless one of them is the partner.
        else -> 1 - 2 * (partner[a] + partner[b])
    }

    /** The probability that a player in the given [role], holding [hand], plays [chosen]. */
    fun probability(context: PlayContext, hand: Long, role: Int, chosen: Int): Double {
        val handSize = java.lang.Long.bitCount(hand)
        if (handSize == 1) return 1.0
        val unseen = (context.played or hand).inv()
        val best = context.bestCard
        val winningCards = if (best < 0) -1L else beaters[best]
        val view = context.views[role]
        val pointWeight = pointWeights[role]
        var unseenPoints = context.pointsLeft
        forEachCard(hand) { unseenPoints -= POINTS[it] }
        var total = 0.0
        var chosenValue = 0.0
        forEachCard(hand) { card ->
            val takes = winningCards and bit(card) != 0L
            val points = context.tablePoints + POINTS[card]
            var score = pointWeight * pointsMoved(context, view, takes, if (takes) card else best, unseen, points, unseenPoints)
            score -= context.costs[card]
            if (card == calledCard) score -= view.revealCost
            val likelihood = exp(score / config.temperature)
            total += likelihood
            if (card == chosen) chosenValue = likelihood
        }
        val random = (config.epsilonPerCard * handSize).coerceAtMost(config.epsilonCap)
        return (1 - random) * chosenValue / total + random / handSize
    }

    /**
     * The points this side can expect from the trick, negative if they go to the other side, once
     * there are [points] on the table and [winner] is the winning card.
     */
    private fun pointsMoved(
        context: PlayContext,
        view: RoleView,
        isMine: Boolean,
        winner: Int,
        unseen: Long,
        points: Int,
        unseenPoints: Int,
    ): Double {
        val winnerAffinity = if (isMine) 1.0 else view.leaderAffinity
        if (context.laterCount == 0) return winnerAffinity * points
        val hold = context.holdChance[java.lang.Long.bitCount(beaters[winner] and unseen)]
        val value = hold * winnerAffinity + (1 - hold) * view.laterAffinity
        val load = if (isMine) view.loadForMe else view.loadForLeader
        val averageCard = unseenPoints.toDouble() / context.unseenCount
        val expected = averageCard * (hold * load + (1 - hold) * config.uncertainLoad * context.laterCount)
        return value * (points + expected.coerceIn(0.0, unseenPoints.toDouble()))
    }
}
