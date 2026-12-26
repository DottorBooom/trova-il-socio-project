package io.github.dottorbooom.trovailsocio.engine

import kotlin.math.pow
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PlayPolicyInvariantsTest {
    private val caller = 4
    private val policy = PlayPolicy(EstimatorConfig.DEFAULT.policy, Suit.COPPE, card("AC").index, caller)

    private fun mask(cards: Collection<Card>) = cards.fold(0L) { all, card -> all or bit(card.index) }

    private fun rolesOf(player: Int) =
        if (player == caller) listOf(Role.CALLER, Role.LONE_CALLER) else listOf(Role.DEFENDER, Role.OPEN_PARTNER, Role.COVERT_PARTNER)

    private fun assertDistribution(context: PlayContext, hand: List<Card>, role: Role) {
        val chances = hand.map { policy.probability(context, mask(hand), role.ordinal, it.index) }
        assertTrue(chances.all { it.isFinite() && it in 0.0..1.0 }, "$role $chances")
        assertEquals(1.0, chances.sum(), 1e-12)
    }

    /** Any moment of a random game: [belief] is given the player about to play. */
    private fun forRandomMoments(count: Int, belief: (Random, Int) -> DoubleArray) {
        val random = Random(11)
        repeat(count) {
            val deck = Card.DECK.shuffled(random)
            val trickIndex = random.nextInt(HAND_SIZE)
            val position = random.nextInt(PLAYER_COUNT)
            val opener = random.nextInt(PLAYER_COUNT)
            val past = deck.take(PLAYER_COUNT * trickIndex)
            val trick = List(position) { Play((opener + it) % PLAYER_COUNT, deck[past.size + it]) }
            val hand = deck.drop(past.size + position).take(HAND_SIZE - trickIndex)
            val player = (opener + position) % PLAYER_COUNT
            val context = policy.context(player, trick, trickIndex, mask(past + trick.map { it.card }), belief(random, player))
            rolesOf(player).forEach { assertDistribution(context, hand, it) }
        }
    }

    @Test
    fun `the chances of the cards in hand add up to one`() = forRandomMoments(3000) { random, _ ->
        val weights = DoubleArray(PLAYER_COUNT) { random.nextDouble().pow(3) }
        DoubleArray(PLAYER_COUNT) { weights[it] / weights.sum() }
    }

    @Test
    fun `a table sure that the player has the called card is no trouble`() = forRandomMoments(1000) { _, player ->
        DoubleArray(PLAYER_COUNT) { if (it == player) 1.0 else 0.0 }
    }

    @Test
    fun `a table almost sure that the caller is alone is no trouble`() = forRandomMoments(1000) { _, _ ->
        val alone = 0.99999999999999
        DoubleArray(PLAYER_COUNT) { if (it == caller) alone else (1 - alone) / 4 }
    }

    @Test
    fun `an open partner does not lead the called ace`() {
        val belief = doubleArrayOf(0.2375, 0.2375, 0.2375, 0.2375, 0.05)
        val context = policy.context(player = 2, emptyList(), trickIndex = 0, played = 0L, belief)
        val hand = cards("AC 4C AD 7D 5S 4S KB 2B")
        fun chance(name: String) = policy.probability(context, mask(hand), Role.OPEN_PARTNER.ordinal, card(name).index)
        for (low in listOf("7D", "5S", "4S", "2B")) assertTrue(chance(low) > chance("AC"), low)
    }

    @Test
    fun `the last card is played for sure`() {
        val context = policy.context(player = 1, emptyList(), trickIndex = 7, played = mask(Card.DECK.take(35)), DoubleArray(5) { 0.2 })
        assertEquals(1.0, policy.probability(context, bit(38), Role.DEFENDER.ordinal, 38))
    }
}
