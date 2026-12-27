package io.github.dottorbooom.trovailsocio.engine.simulation

import io.github.dottorbooom.trovailsocio.engine.*
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The checks that the mixed table had to pass before being frozen, with the thresholds written in
 * docs/third-bot-protocol.md. They only look at how the bots play: the estimator is never used.
 */
class MixedTableTest {
    private val firstSeed = 39_000_000

    private fun tables(count: Int, cohort: Cohort = Cohort.NATURAL) =
        (firstSeed until firstSeed + count).map { seat(it, BotKind.MIXED_TABLE, cohort) }

    private val Seating.callerBot get() = bots[setup.caller] as MixedTableBot
    private val Seating.partnerBot get() = bots[holder] as MixedTableBot

    @Test
    fun `games are complete, legal and always the same for a seed`() {
        for (cohort in Cohort.entries) for ((offset, table) in tables(200, cohort).withIndex()) {
            val end = table.play().last()
            assertEquals(GamePhase.FINISHED, end.phase)
            assertEquals(end, seat(firstSeed + offset, BotKind.MIXED_TABLE, cohort).play().last())
            assertTrue(table.setup.target == DEFAULT_TARGET || table.called.rank == Rank.TWO)
        }
    }

    @Test
    fun `calls come in the intended shares, with hands to match`() {
        val deals = List(10_000) { mixedTableDeal(Random(firstSeed + it), Cohort.NATURAL) }
        fun near(expected: Double, name: String, isCounted: (MixedTableDeal) -> Boolean) {
            val share = deals.count(isCounted) / 10_000.0
            println("$name: %.2f%%, intended %.2f%%".format(100 * share, 100 * expected))
            assertEquals(expected, share, 0.015, name)
        }
        fun MixedTableDeal.isAlone() = auction.called in hands[auction.caller]
        for (type in CallType.entries) near(type.share, "$type") { it.type == type }
        near(CallType.entries.sumOf { it.share * it.aloneShare }, "alone") { it.isAlone() }
        for (deal in deals) {
            val hand = deal.hands[deal.auction.caller]
            val trumps = hand.filter { it.suit == deal.auction.called.suit }
            val sideLoads = (hand - trumps.toSet()).count { it.rank.isLoad }
            assertTrue(
                when (deal.type) {
                    CallType.STRONG -> trumps.size >= 4 || trumps.size == 3 && trumps.any { it.rank.isLoad }
                    CallType.SHORT -> trumps.size in 2..3 && sideLoads >= 2
                    CallType.GAMBLE -> trumps.size <= 1 && sideLoads >= 1 && !deal.isAlone()
                },
            )
        }
        for (type in CallType.entries) {
            val trumps = deals.filter { it.type == type && !it.isAlone() }
                .map { deal -> deal.hands[deal.auction.caller].count { it.suit == deal.auction.called.suit } }
            println("$type: %.2f trumps with a partner".format(trumps.average()))
        }
        println("blind first trick: ${deals.count { it.auction.target >= 70 }} in 10000")
    }

    @Test
    fun `callers who cash play more trumps early than those who hold`() {
        val early = tables(4000).filter { it.callType == CallType.STRONG }.groupBy({ it.callerBot.rhythm }) { table ->
            table.play().last().tricks.take(3).count { trick ->
                trick.plays.any { it.player == table.setup.caller && it.card.suit == table.called.suit }
            }
        }.mapValues { it.value.average() }
        println("Trumps in the first three tricks: $early")
        assertTrue(early.getValue(Rhythm.CASHES) >= 1.5, "$early")
        assertTrue(early.getValue(Rhythm.HOLDS) <= 1.0, "$early")
    }

    @Test
    fun `partners who pretend sometimes take small tricks from the caller`() {
        var chances = 0
        var taken = 0
        for (table in tables(4000).filter { it.holder != it.setup.caller && it.partnerBot.cover == Cover.PRETENDS }) {
            val tricks = table.play().last().tricks.drop(if (table.setup.isFirstTrickBlind) 1 else 0)
            var hand = table.hands[table.holder]
            for ((index, trick) in tricks.withIndex()) {
                if (index + 1 > table.partnerBot.lastCoveredTrick) break
                val position = trick.plays.indexOfFirst { it.player == table.holder }
                val before = trick.plays.take(position)
                val card = trick.plays[position].card
                fun takes(it: Card) = winningPlay(before + Play(table.holder, it), table.called.suit)?.player == table.holder
                val isCallerWinning = winningPlay(before, table.called.suit)?.player == table.setup.caller
                if (isCallerWinning && before.sumOf { it.card.points } < 10 && hand.any(::takes)) {
                    chances++
                    if (takes(card)) taken++
                }
                hand = hand - card
                if (card == table.called) break
            }
        }
        val share = taken.toDouble() / chances
        println("Small tricks taken from the caller under cover: %.1f%% of $chances".format(100 * share))
        assertTrue(share in 0.10..0.40, "$share")
    }

    @Test
    fun `every role does better than a player who draws cards at random`() {
        for (role in listOf(Role.CALLER, Role.OPEN_PARTNER, Role.DEFENDER)) {
            val gains = (firstSeed until firstSeed + 16_000).toList().parallelStream().map { seed ->
                fun points(isReplaced: Boolean): Int {
                    val table = seat(seed, BotKind.MIXED_TABLE, Cohort.WITH_PARTNER)
                    val callerSide = setOf(table.setup.caller, table.holder)
                    val player = when (role) {
                        Role.CALLER -> table.setup.caller
                        Role.DEFENDER -> table.setup.players.indices.first { it !in callerSide }
                        else -> table.holder
                    }
                    val bots = table.bots.mapIndexed { index, bot -> if (isReplaced && index == player) RandomBot(Random(seed)) else bot }
                    val end = Seating(table.setup, table.called, table.hands, bots, table.random).play().last()
                    return end.tricks.filter { (it.winner in callerSide) == (player in callerSide) }.sumOf { it.points }
                }
                (points(false) - points(true)).toDouble()
            }.toList()
            val mean = gains.average()
            val margin = 1.96 * sqrt(gains.sumOf { (it - mean) * (it - mean) } / (gains.size - 1) / gains.size)
            println("$role: %+.1f points over a random player, give or take %.1f".format(mean, margin))
            assertTrue(mean - margin > 0, "$role: $mean, $margin")
        }
    }

    @Test
    fun `players at the same table differ`() {
        val bots = tables(4000).flatMap { it.bots }.map { it as MixedTableBot }
        for (profile in Profile.entries) assertTrue(abs(bots.count { it.profile == profile } / 20_000.0 - profile.share) < 0.015)
        for (cover in Cover.entries) assertTrue(abs(bots.count { it.cover == cover } / 20_000.0 - cover.share) < 0.015)
    }

    /** What a bot plays most of the times. The caller is seat 0, trumps are coppe, the called card is the three. */
    private fun usual(game: Game, hand: String, role: Role): Card =
        List(301) { MixedTableBot(role, game.currentPlayer!!, Random(it)).choose(game, cards(hand)) }
            .groupingBy { it }.eachCount().maxBy { it.value }.key

    @Test
    fun `the last player takes points from opponents and gives them to friends`() {
        val callerWins = Game.start(setup(opener = 0)).playAll("KD 4D 5D 6D")
        assertEquals(card("AD"), usual(callerWins, "AS AD 2B 4C", Role.DEFENDER))
        val sure = Game.start(setup(opener = 0)).playAll("AC 4D 5D 6D")
        assertEquals(card("AS"), List(301) { MixedTableBot(Role.OPEN_PARTNER, 4, Random(it)) }.filter { it.cover == Cover.OPEN }
            .map { it.choose(sure, cards("AS KS 2B 4B")) }.groupingBy { it }.eachCount().maxBy { it.value }.key)
    }

    @Test
    fun `the called card is mostly held back at first`() {
        // Its holder can take ten points from an opponent only with it.
        val game = Game.start(setup(opener = 1)).playAll("3D 4S 5S")
        val shown = List(2000) { MixedTableBot(Role.OPEN_PARTNER, 4, Random(it)).choose(game, cards("3C 2B 4B 5B")) }.count { it == card("3C") }
        assertTrue(shown in 100..500, "$shown")
    }
}
