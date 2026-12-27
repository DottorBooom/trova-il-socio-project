package io.github.dottorbooom.trovailsocio.engine.simulation

import io.github.dottorbooom.trovailsocio.engine.*
import kotlin.random.Random

// The third held-out opponent, described in docs/third-bot-protocol.md. It was frozen before the
// estimator met it: it must not be adjusted afterwards, nor used to choose any parameter.

/** Why a player won the auction. [aloneShare] is how often they then call a card of their own. */
internal enum class CallType(val share: Double, val aloneShare: Double, val stepDown: Double) {
    /** Four trumps or more, or three with the ace or the three. */
    STRONG(0.55, 0.08, 0.50),

    /** Two or three trumps, backed by at least two aces or threes of other suits. */
    SHORT(0.35, 0.02, 0.25),

    /** One trump or none. */
    GAMBLE(0.10, 0.0, 0.10),
}

internal enum class Profile(val share: Double, val slips: Double) { CAREFUL(0.30, 0.03), AVERAGE(0.45, 0.08), CARELESS(0.25, 0.15) }

/** Whether a caller plays trumps early or keeps them. */
internal enum class Rhythm { CASHES, HOLDS }

/** How a partner hides: never, up to a certain trick, or whenever they feel like it. */
internal enum class Cover(val share: Double) { OPEN(0.30), PRETENDS(0.45), OPPORTUNIST(0.25) }

private fun <T> List<T>.draw(random: Random, share: (T) -> Double): T {
    var left = random.nextDouble() * sumOf(share)
    return firstOrNull { left -= share(it); left < 0 } ?: last { share(it) > 0 }
}

internal class MixedTableDeal(val hands: List<Set<Card>>, val auction: Auction, val type: CallType)

/** Draws the type of call first, then deals until somebody has a hand for it. */
internal fun mixedTableDeal(random: Random, cohort: Cohort): MixedTableDeal {
    val type = CallType.entries.draw(random) {
        when (cohort) {
            Cohort.NATURAL -> it.share
            Cohort.ALONE -> it.share * it.aloneShare
            Cohort.WITH_PARTNER -> it.share * (1 - it.aloneShare)
        }
    }
    val isAlone = if (cohort == Cohort.NATURAL) random.nextDouble() < type.aloneShare else cohort == Cohort.ALONE
    while (true) {
        val hands = deal(random)
        val bids = hands.indices.flatMap { seat -> Suit.entries.map { seat to it } }
            .mapNotNull { (seat, suit) -> bid(hands[seat], suit, type, random)?.let { Triple(seat, suit, it) } }
        val (caller, suit) = bids.maxByOrNull { it.third } ?: continue
        val own = Rank.entries.filter { Card(it, suit) in hands[caller] }
        val callable = (if (isAlone) own else Rank.entries - own.toSet()).reversed()
        var index = 0
        while (index < callable.lastIndex && random.nextDouble() < type.stepDown) index++
        val target = if (callable[index] == Rank.TWO) listOf(61, 65, 70, 75).random(random) else DEFAULT_TARGET
        return MixedTableDeal(hands, Auction(caller, Card(callable[index], suit), target), type)
    }
}

/** How much a hand is worth with [suit] as trumps, or null if it does not suit this [type] of call. */
private fun bid(hand: Set<Card>, suit: Suit, type: CallType, random: Random): Double? {
    val trumps = hand.filter { it.suit == suit }
    val highTrumps = trumps.count { it.rank.isLoad }
    val sideLoads = hand.count { it.suit != suit && it.rank.isLoad }
    val isStrong = trumps.size >= 4 || trumps.size == 3 && highTrumps > 0
    val chance = random.nextDouble(2.0)
    return when (type) {
        CallType.STRONG -> (trumps.size + highTrumps + 0.5 * sideLoads + chance).takeIf { isStrong }
        CallType.SHORT -> (trumps.size + highTrumps + 0.5 * sideLoads + chance).takeIf { !isStrong && trumps.size in 2..3 && sideLoads >= 2 }
        CallType.GAMBLE -> chance.takeIf { trumps.size <= 1 && sideLoads >= 1 }
    }
}

/**
 * One of five different players. On every turn it draws an intention (to take the trick, to give
 * points, to discard) from fixed chances, then looks for the card that serves it.
 */
internal class MixedTableBot(private val role: Role, private val seat: Int, private val random: Random) : Bot {
    val profile: Profile = Profile.entries.draw(random) { it.share }
    val rhythm: Rhythm = if (random.nextBoolean()) Rhythm.CASHES else Rhythm.HOLDS
    val cover: Cover = Cover.entries.draw(random) { it.share }

    /** The last trick, counting from 1, in which a partner who [Cover.PRETENDS] does so. */
    val lastCoveredTrick: Int = random.nextInt(4, 7)
    private val grit = random.nextDouble(0.7, 1.3)
    private val posesAsAccompanied = random.nextDouble() < 0.25
    private val isPartner = role == Role.OPEN_PARTNER || role == Role.COVERT_PARTNER

    private enum class Stance { CALLER, LONE_CALLER, PARTNER, DEFENDER }

    /** From the card least missed to the most precious one. */
    private enum class Value { BLANK, FIGURE, LOW_TRUMP, LOAD, TRUMP_FIGURE, HIGH_TRUMP }

    override fun choose(game: Game, hand: List<Card>): Card {
        val turn = Turn(game, hand)
        val card = turn.decide()
        // Partners often think twice before showing the called card.
        val isTooSoon = isPartner && card == game.calledCard && turn.number <= 5 && hand.size > 1
        return if (isTooSoon && random.nextDouble() >= 0.40) Turn(game, hand - card).decide() else card
    }

    private inner class Turn(val game: Game, val hand: List<Card>) {
        /** The current trick, counting from 1. */
        val number = game.completedTricks.size + 1
        private val trump = game.trump
        private val caller = game.setup.caller
        private val plays = game.currentTrick?.plays.orEmpty()
        private val points = plays.sumOf { it.card.points }
        private val isLast = plays.size == PLAYER_COUNT - 1

        /** Who has shown the called card, if anybody. */
        private val revealed = game.calledCard?.let { called -> game.plays.find { it.card == called }?.player }

        fun decide(): Card {
            if (random.nextDouble() < profile.slips) return slip()
            val pretends = isPartner && trump != null && revealed == null && when (cover) {
                Cover.OPEN -> false
                Cover.PRETENDS -> number <= lastCoveredTrick
                Cover.OPPORTUNIST -> random.nextBoolean()
            }
            val stance = when {
                role == Role.CALLER -> Stance.CALLER
                role == Role.LONE_CALLER -> if (posesAsAccompanied) Stance.CALLER else Stance.LONE_CALLER
                isPartner && trump != null && !pretends -> Stance.PARTNER
                else -> Stance.DEFENDER
            }
            if (plays.isEmpty()) return lead(stance)
            return if (pretends) pretend() else follow(stance)
        }

        /** Usually a plausible mistake, now and then any card. */
        private fun slip(): Card =
            if (random.nextDouble() < 0.8) hand.sortedWith(compareBy({ value(it) }, { it.rank })).take(3).random(random) else hand.random(random)

        private fun value(card: Card) = when {
            card.suit == trump -> if (card.rank.isLoad) Value.HIGH_TRUMP else if (card.points > 0) Value.TRUMP_FIGURE else Value.LOW_TRUMP
            card.rank.isLoad -> Value.LOAD
            card.points > 0 -> Value.FIGURE
            else -> Value.BLANK
        }

        private fun having(value: Value) = hand.filter { value(it) == value }

        private fun discard(): Card {
            val least = hand.minOf(::value)
            val cards = having(least).shuffled(random).sortedBy { it.rank }
            return if (cards.size > 1 && random.nextDouble() < 0.25) cards.drop(1).random(random) else cards.first()
        }

        private fun lead(stance: Stance): Card {
            val trumps = hand.filter { it.suit == trump }
            if ((stance == Stance.CALLER || stance == Stance.LONE_CALLER) && number <= 4 && trumps.size >= 2) {
                if (random.nextDouble() < if (rhythm == Rhythm.CASHES) 0.90 else 0.05) {
                    return trumps.filter { !it.rank.isLoad }.randomOrNull(random) ?: trumps.minBy { it.rank }
                }
            }
            if (stance == Stance.PARTNER && caller in game.setup.turnOrderFrom(seat).takeLast(2) && random.nextDouble() < 0.50) {
                having(Value.FIGURE).maxByOrNull { it.rank }?.let { return it }
            }
            val blanks = having(Value.BLANK)
            val draw = random.nextDouble()
            val card = when {
                draw < 0.60 -> blanks.groupBy { it.suit }.values.maxByOrNull { same -> hand.count { it.suit == same.first().suit } }?.minBy { it.rank }
                draw < 0.85 -> blanks.randomOrNull(random)
                else -> having(Value.FIGURE).randomOrNull(random)
            }
            return card ?: discard()
        }

        private fun follow(stance: Stance): Card = if (trusts(stance, leader().player)) support() else contest()

        private fun leader() = checkNotNull(winningPlay(plays, trump))

        /** Partners under cover do not just throw away the card they need least. */
        private fun pretend(): Card {
            val draw = random.nextDouble()
            if (points >= 10) return if (draw < 0.50) follow(Stance.PARTNER) else neutral()
            return when {
                draw < 0.45 -> follow(Stance.DEFENDER)
                draw < 0.80 || leader().player != caller -> neutral()
                else -> having(Value.FIGURE).randomOrNull(random) ?: neutral()
            }
        }

        private fun neutral(): Card = (having(Value.BLANK) + having(Value.FIGURE)).randomOrNull(random) ?: discard()

        private fun contest(): Card {
            val winners = hand.filter { winningPlay(plays + Play(seat, it), trump)?.player == seat }
            if (winners.isEmpty()) return discard()
            if (isLast) {
                winners.filter { value(it) == Value.LOAD }.maxByOrNull { it.rank }
                    ?.let { return if (random.nextDouble() < 0.95) it else discard() }
            }
            val cheapest = winners.minWith(compareBy({ value(it) }, { it.rank }))
            val column = if (points < 2) 0 else if (points < 10) 1 else 2
            val chance = when (value(cheapest)) {
                Value.LOW_TRUMP -> LOW_TRUMP
                Value.TRUMP_FIGURE -> TRUMP_FIGURE
                Value.HIGH_TRUMP -> HIGH_TRUMP
                else -> PLAIN
            }[column] * grit * when {
                cheapest.suit == trump -> eagerness()
                // Others may still take an ace or a three.
                value(cheapest) == Value.LOAD -> 0.3
                else -> 1.0
            } * if (isLast) 3.0 else 1.0
            return if (random.nextDouble() < chance.coerceAtMost(0.95)) cheapest else discard()
        }

        /** How much more, or less, than usual this player spends trumps now. */
        private fun eagerness(): Double {
            val late = if (number >= 6) 1.5 else 1.0
            if (role != Role.CALLER && role != Role.LONE_CALLER) return late
            return late * when (rhythm) {
                Rhythm.CASHES -> if (number <= 5) 3.0 else 1.0
                Rhythm.HOLDS -> if (number <= 5) 0.5 else 1.5
            }
        }

        private fun support(): Card {
            val draw = random.nextDouble()
            val gift = if (isSafe()) {
                if (draw < 0.80) (having(Value.FIGURE) + having(Value.LOAD)).maxByOrNull { it.points } else null
            } else when {
                draw < 0.35 -> having(Value.FIGURE).maxByOrNull { it.rank }
                draw < 0.45 -> having(Value.LOAD).maxByOrNull { it.rank }
                else -> null
            }
            return gift ?: discard()
        }

        /** Whether, as far as this player remembers, nothing can take the trick from who is winning it. */
        private fun isSafe(): Boolean {
            if (isLast) return true
            val remembered = game.plays.map { it.card }.filter {
                when (profile) {
                    Profile.CAREFUL -> true
                    Profile.AVERAGE -> it.suit == trump || it.rank.isLoad
                    Profile.CARELESS -> false
                }
            }
            val possible = Card.DECK - (hand + remembered + plays.map { it.card }).toSet()
            return trump != null && possible.none { winningPlay(listOf(leader(), Play(seat, it)), trump)?.card == it }
        }

        private fun trusts(stance: Stance, other: Int): Boolean = when (stance) {
            Stance.PARTNER -> other == caller
            Stance.LONE_CALLER -> false
            Stance.CALLER -> if (revealed != null) other == revealed else isSuspected(other)
            Stance.DEFENDER -> other != caller && other != revealed && (revealed != null || !isSuspected(other))
        }

        /** Whether [other] looks like the partner: they gave points to the caller, and took none of the tricks that matter. */
        private fun isSuspected(other: Int): Boolean {
            if (trump == null || profile == Profile.CARELESS) return false
            val readable = game.tricks.drop(if (game.setup.isFirstTrickBlind) 1 else 0)
            val recalled = if (profile == Profile.CAREFUL) readable else readable.takeLast(if (plays.isEmpty()) 3 else 4)
            var given = 0
            for (trick in recalled) {
                val position = trick.plays.indexOfFirst { it.player == other }
                if (position < 1) continue
                val before = trick.plays.take(position)
                if (winningPlay(before, trump)?.player != caller) continue
                val card = trick.plays[position].card
                val takes = winningPlay(before + Play(other, card), trump)?.player == other
                if (takes && before.sumOf { it.card.points } >= 5) return false
                if (!takes) given += card.points
            }
            return given >= 10
        }
    }

    /** The chances to take a trick from an opponent, with 0-1, 2-9 and 10 or more points on the table. */
    private companion object {
        val PLAIN = doubleArrayOf(0.35, 0.70, 0.90)
        val LOW_TRUMP = doubleArrayOf(0.08, 0.50, 0.95)
        val TRUMP_FIGURE = doubleArrayOf(0.03, 0.18, 0.80)
        val HIGH_TRUMP = doubleArrayOf(0.01, 0.06, 0.50)
    }
}
