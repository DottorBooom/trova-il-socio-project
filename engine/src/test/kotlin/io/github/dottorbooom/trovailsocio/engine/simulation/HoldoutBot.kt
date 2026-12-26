package io.github.dottorbooom.trovailsocio.engine.simulation

import io.github.dottorbooom.trovailsocio.engine.*
import kotlin.random.Random

/**
 * A player kept aside to check the estimator: its behaviour must never be used to choose the
 * parameters of the estimate, nor be adjusted after seeing how the estimate does against it.
 *
 * It shares no logic with [RuleBot]. It remembers the cards gone, so it knows which ones can still
 * be beaten; it prices its trumps in tiers against the points on the table; it judges the others
 * by counting telling plays; and it gives half a load when a trick is likely, but not sure, to hold.
 */
internal class HoldoutBot(var role: Role, private val seat: Int, private val random: Random) : Bot {
    /** How many points it wants for its trumps, compared to an average player. */
    private val thrift = random.nextDouble(0.7, 1.4)
    private val boldness = random.nextDouble()

    override fun choose(game: Game, hand: List<Card>): Card {
        if (random.nextDouble() < SLIP) return hand.random(random)
        val table = Table(game, hand)
        val leader = table.leader ?: return lead(table)
        if (role == Role.COVERT_PARTNER && game.trump != null) return table.lightest()
        return if (trusts(game, leader.player)) support(table) else oppose(table)
    }

    private inner class Table(val game: Game, val hand: List<Card>) {
        val trump = game.trump
        val plays = game.currentTrick?.plays.orEmpty()
        val points = plays.sumOf { it.card.points }
        val playersAfter = PLAYER_COUNT - 1 - plays.size
        val leader = winningPlay(plays, trump)
        private val unseen = Card.DECK - game.plays.map { it.card }.toSet() - hand.toSet()
        val plain = hand.filter { it.suit != trump }
        val trumps = hand.filter { it.suit == trump }.sortedBy { it.rank }

        fun takes(card: Card) = winningPlay(plays + Play(seat, card), trump)?.player == seat

        fun canBeBeaten(card: Card) = unseen.any { winningPlay(listOf(Play(0, card), Play(1, it)), trump)?.player == 1 }

        /** The card least missed; among equals, one that gets rid of a short suit. */
        fun lightest(): Card = hand.minBy { card ->
            val value = if (card.suit == trump) 4.0 + trumpPrice(card) else card.points * 3.0
            value + hand.count { it.suit == card.suit } * 0.1 + card.rank.ordinal * 0.01
        }
    }

    private fun lead(table: Table): Card {
        val isCaller = role == Role.CALLER || role == Role.LONE_CALLER
        // A caller with many trumps plays them to exhaust those of the others.
        if (isCaller && table.trump != null && table.trumps.size >= maxOf(3, table.hand.size / 2)) {
            return table.trumps[table.trumps.size / 2]
        }
        // An open partner leads points when the caller has the last word.
        val lastToPlay = table.game.setup.turnOrderFrom(seat).last()
        if (role == Role.OPEN_PARTNER && table.trump != null && lastToPlay == table.game.setup.caller) {
            table.plain.filter { it.points in 2..4 }.maxByOrNull { it.points }?.let { return it }
        }
        val longest = table.plain.groupBy { it.suit }.values.maxByOrNull { it.size } ?: return table.lightest()
        return longest.minBy { it.points * 10 + it.rank.ordinal }.takeIf { it.points < 10 } ?: table.lightest()
    }

    private fun support(table: Table): Card {
        val gifts = table.plain.filter { it.points > 0 }
        val isSafe = table.playersAfter == 0 || !table.canBeBeaten(checkNotNull(table.leader).card)
        val gift = when {
            isSafe -> gifts.maxByOrNull { it.points }
            table.playersAfter == 1 -> gifts.filter { !it.rank.isLoad }.maxByOrNull { it.points }
            else -> null
        }
        return gift ?: table.lightest()
    }

    private fun oppose(table: Table): Card {
        val winners = table.hand.filter(table::takes)
        val plain = winners.filter { it.suit != table.trump }
        if (table.playersAfter == 0) plain.maxByOrNull { it.points }?.let { return it }
        // With others still to play, only cards that are the best left in their suit are worth a try.
        val masters = plain.filter { card -> card.points > 0 && plain.none { it.suit == card.suit && it.rank > card.rank } && !isOutranked(table, card) }
        if (masters.isNotEmpty() && random.nextDouble() < 0.2 + 0.4 * boldness) return masters.minBy { it.points }
        val patience = if (table.playersAfter > 0) 1.5 else 1.0
        val hurry = if (table.hand.size <= 3) 0.5 else 1.0
        return winners.filter { it.suit == table.trump }.minByOrNull { it.rank }
            ?.takeIf { table.points >= (trumpPrice(it) + secrecy(table, it)) * thrift * patience * hurry }
            ?: table.lightest()
    }

    private fun isOutranked(table: Table, card: Card) =
        table.game.remainingCards.any { it.suit == card.suit && it.rank > card.rank && it !in table.hand }

    /** Partners do not like to show the called card. */
    private fun secrecy(table: Table, card: Card) = if (card == table.game.calledCard) 8.0 else 0.0

    private fun trumpPrice(card: Card) = when {
        card.rank <= Rank.SIX -> 3.0
        card.rank <= Rank.KNIGHT -> 8.0
        else -> 14.0
    }

    private fun trusts(game: Game, other: Int): Boolean {
        val caller = game.setup.caller
        return when {
            game.trump == null -> seat != caller && other != caller
            role == Role.LONE_CALLER -> false
            role == Role.CALLER -> other == suspect(game)
            role == Role.DEFENDER -> other != caller && other != suspect(game)
            else -> other == caller
        }
    }

    /** The one player, if any, whose plays gave them away as the partner. */
    private fun suspect(game: Game): Int? {
        val caller = game.setup.caller
        val clues = IntArray(PLAYER_COUNT)
        for (trick in game.tricks.drop(if (game.setup.isFirstTrickBlind) 1 else 0)) {
            for (position in 1 until trick.plays.size) {
                val play = trick.plays[position]
                val leader = checkNotNull(winningPlay(trick.plays.take(position), game.trump))
                val overtakes = winningPlay(trick.plays.take(position + 1), game.trump) == play
                clues[play.player] += when {
                    leader.player == caller -> if (overtakes) -2 else if (play.card.rank.isLoad) 3 else if (play.card.points > 0) 1 else 0
                    !overtakes && play.card.rank.isLoad -> -2
                    else -> 0
                }
            }
        }
        val others = clues.indices.filter { it != caller && it != seat }
        val top = others.maxBy { clues[it] }
        return top.takeIf { clues[top] >= 3 && others.count { clues[it] == clues[top] } == 1 }
    }

    private companion object {
        const val SLIP = 0.07
    }
}

/**
 * A partner who hides at first and then, for good, plays openly: after one to four tricks, or as
 * soon as there are enough points on the table. One in four never hides.
 */
internal class DelayedRevealPartnerBot(seat: Int, private val random: Random) : Bot {
    private val player = HoldoutBot(if (random.nextDouble() < 0.25) Role.OPEN_PARTNER else Role.COVERT_PARTNER, seat, random)
    private val hiddenTricks = random.nextInt(1, 5)
    private val temptingPoints = random.nextInt(10, 21)

    val isOpen: Boolean get() = player.role == Role.OPEN_PARTNER

    override fun choose(game: Game, hand: List<Card>): Card {
        val points = game.currentTrick?.points ?: 0
        if (game.completedTricks.size >= hiddenTricks || points >= temptingPoints) player.role = Role.OPEN_PARTNER
        return player.choose(game, hand)
    }
}

/** Plays any card: nothing can be learnt from it. */
internal class RandomBot(private val random: Random) : Bot {
    override fun choose(game: Game, hand: List<Card>): Card = hand.random(random)
}
