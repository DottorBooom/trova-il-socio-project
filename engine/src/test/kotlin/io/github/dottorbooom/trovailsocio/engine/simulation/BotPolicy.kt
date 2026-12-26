package io.github.dottorbooom.trovailsocio.engine.simulation

import io.github.dottorbooom.trovailsocio.engine.*
import kotlin.math.exp
import kotlin.math.pow

/**
 * How the scoring bots play. This is a frozen copy of the first model of the estimator, on purpose
 * not shared with it: changes to the estimator must be measured on the very same games.
 */
internal data class BotConfig(
    val epsilon: Double = 0.08,
    val temperature: Double = 1.0,
    val callerPoints: Double = 0.20,
    val partnerPoints: Double = 0.20,
    val defenderPoints: Double = 0.20,
    val expectedPointsPerPlayer: Double = 2.5,
    val contest: Double = 0.5,
    val trumpCost: Double = 0.6,
    val trumpRankCost: Double = 0.2,
    val loadCost: Double = 0.8,
    val figurePointCost: Double = 0.1,
    val revealCost: Double = 2.0,
    val covertFirst: Double = 0.8,
    val covertLast: Double = 0.1,
    val covertStopPoints: Double = 20.0,
)

/**
 * The public situation in which one card is played, digested so that many possible hands can be
 * evaluated quickly. Sets of cards are bit masks over [Card.index].
 */
internal class BotContext(
    /** Cards played before this one. */
    val played: Long,
    /** Card winning the trick, or -1 when leading. */
    val bestCard: Int,
    val tablePoints: Int,
    val expectedPoints: Double,
    /** For each number of unseen cards able to beat a card, the chance that it holds until the end. */
    val holdChance: DoubleArray,
    /** By role: from -1 (certain opponent) to 1 (certain teammate), for whoever is winning. */
    val leaderAffinity: DoubleArray,
    /** By role: the average affinity of the players still to play. */
    val laterAffinity: DoubleArray,
    val revealCost: Double,
)

/**
 * The model of how people play: each card gets a score made of the points it is expected to move
 * towards the player's own side, minus the cost of giving that card up. Scores become
 * probabilities through a softmax, mixed with a small share of random plays.
 */
internal class BotPolicy(private val config: BotConfig, trump: Suit, private val calledCard: Int, private val caller: Int) {
    private val beaters = LongArray(Card.DECK.size)
    private val costs = DoubleArray(Card.DECK.size)
    private val pointWeights = DoubleArray(Role.entries.size)

    init {
        for (card in Card.DECK) {
            beaters[card.index] = Card.DECK
                .filter { winningPlay(listOf(Play(0, card), Play(1, it)), trump)?.player == 1 }
                .fold(0L) { mask, other -> mask or bit(other.index) }
            costs[card.index] = when {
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
    fun context(player: Int, trick: List<Play>, trickIndex: Int, played: Long, belief: DoubleArray): BotContext {
        val tablePoints = trick.sumOf { it.card.points }
        var best = -1
        var leader = -1
        for (play in trick) {
            if (best < 0 || beaters[best] and bit(play.card.index) != 0L) {
                best = play.card.index
                leader = play.player
            }
        }
        val later = (0 until PLAYER_COUNT).filter { seat -> seat != player && trick.none { it.player == seat } }
        val handSize = HAND_SIZE - trickIndex
        val unseen = Card.DECK.size - java.lang.Long.bitCount(played) - handSize
        val holdChance = DoubleArray(Card.DECK.size + 1) { count ->
            if (later.isEmpty()) return@DoubleArray 1.0
            val missing = 1 - (count.toDouble() / unseen).coerceAtMost(1.0)
            (1 - config.contest * (1 - missing.pow(handSize))).pow(later.size)
        }
        val progress = trickIndex / (HAND_SIZE - 1.0)
        val affinities = affinities(player, belief, bluff(progress, tablePoints))
        return BotContext(
            played = played,
            bestCard = best,
            tablePoints = tablePoints,
            expectedPoints = later.size * config.expectedPointsPerPlayer,
            holdChance = holdChance,
            leaderAffinity = DoubleArray(affinities.size) { if (leader < 0) 0.0 else affinities[it][leader] },
            laterAffinity = DoubleArray(affinities.size) { role ->
                if (later.isEmpty()) 0.0 else later.sumOf { affinities[role][it] } / later.size
            },
            revealCost = config.revealCost * (1 - progress),
        )
    }

    /** How much a covert partner is posing as a defender, from 0 to 1. */
    private fun bluff(progress: Double, tablePoints: Int): Double {
        val strength = config.covertFirst + (config.covertLast - config.covertFirst) * progress
        return strength * (1 - tablePoints / config.covertStopPoints).coerceAtLeast(0.0)
    }

    /** For each role, how much [player] sees every other seat as a teammate. */
    private fun affinities(player: Int, belief: DoubleArray, bluff: Double): Array<DoubleArray> {
        // Players know whether they have the called card, so they leave themselves out of the belief.
        val others = (1 - belief[player]).coerceAtLeast(1e-9)
        val asCaller = DoubleArray(PLAYER_COUNT) { 2 * belief[it] / others - 1 }
        val asPartner = DoubleArray(PLAYER_COUNT) { if (it == caller) 1.0 else -1.0 }
        val asDefender = DoubleArray(PLAYER_COUNT) { if (it == caller) -1.0 else 1 - 2 * belief[it] / others }
        return Array(Role.entries.size) { role ->
            when (Role.entries[role]) {
                Role.CALLER -> asCaller
                Role.LONE_CALLER -> DoubleArray(PLAYER_COUNT) { -1.0 }
                Role.OPEN_PARTNER -> asPartner
                Role.COVERT_PARTNER ->
                    DoubleArray(PLAYER_COUNT) { bluff * asDefender[it] + (1 - bluff) * asPartner[it] }
                Role.DEFENDER -> asDefender
            }
        }
    }

    /** The probability that a player in the given [role], holding [hand], plays [chosen]. */
    fun probability(context: BotContext, hand: Long, role: Int, chosen: Int): Double {
        val unseen = (context.played or hand).inv()
        val best = context.bestCard
        val leaderAffinity = context.leaderAffinity[role]
        val laterAffinity = context.laterAffinity[role]
        val winningCards = if (best < 0) -1L else beaters[best]
        // How good it is for this side to leave the trick to whoever is winning it.
        val leaveValue = if (best < 0) 0.0 else {
            val hold = context.holdChance[java.lang.Long.bitCount(beaters[best] and unseen)]
            hold * leaderAffinity + (1 - hold) * laterAffinity
        }
        val basePoints = context.tablePoints + context.expectedPoints
        val pointWeight = pointWeights[role]
        var total = 0.0
        var chosenValue = 0.0
        forEachCard(hand) { card ->
            val value = if (winningCards and bit(card) != 0L) {
                val hold = context.holdChance[java.lang.Long.bitCount(beaters[card] and unseen)]
                hold + (1 - hold) * laterAffinity
            } else {
                leaveValue
            }
            var score = pointWeight * value * (basePoints + Card.DECK[card].points) - costs[card]
            if (card == calledCard) score -= context.revealCost
            val likelihood = exp(score / config.temperature)
            total += likelihood
            if (card == chosen) chosenValue = likelihood
        }
        return (1 - config.epsilon) * chosenValue / total + config.epsilon / java.lang.Long.bitCount(hand)
    }
}
