package io.github.dottorbooom.trovailsocio.engine.simulation

import io.github.dottorbooom.trovailsocio.engine.*
import java.io.File
import kotlin.random.Random

/** A game as the app would export it, played at random, in one of the situations that matter. */
internal class ReplaySample(val name: String, val record: GameRecord, val config: EstimatorConfig = EstimatorConfig.DEFAULT) {
    fun export(): GameExport {
        val timeline = EstimateTimeline(PartnerEstimator(config), record.canonicalSeats).updateTimed(record.game)
        return GameExport.of(record, timeline, config, seed = 0, appVersion = "test", engineCommit = "test")
    }
}

/** Cards are drawn at random, but the called one comes out only when its holder has nothing else, or [soon]. */
internal fun replaySamples(): List<ReplaySample> {
    fun play(seed: Int, start: (List<Set<Card>>) -> GameSetup, suit: Suit = Suit.COPPE, cards: Int = 40, soon: Boolean = false): GameRecord {
        val random = Random(seed)
        val hands = deal(random)
        var record = GameRecord(Game.start(start(hands)))
        while (record.game.phase != GamePhase.FINISHED && record.game.plays.size < cards) {
            val game = record.game
            if (game.phase == GamePhase.AWAITING_SUIT) {
                record = record.declareSuit(suit)
                continue
            }
            val hand = hands[game.currentPlayer!!] - game.plays.map { it.card }.toSet()
            val called = Card(game.setup.calledRank, suit)
            val choice = if (soon && called in hand && game.plays.size > 10) setOf(called) else (hand - called).ifEmpty { hand }
            record = record.play(choice.random(random))
        }
        return record
    }
    fun holder(hands: List<Set<Card>>, card: String) = hands.indexOfFirst { card(card) in it }
    val table = GameRules()

    val corrected = play(5, { setup(caller = 1, opener = 3, me = 2, rules = table) }, cards = 7)
        .let { it.undo().undo().undo().undo().undo().undo().undo() }
        .play(card("5D")).correctPlayer(0, 4).play(card("7D")).play(card("JD")).play(card("2D")).play(card("4D")).play(card("6S"))
    return listOf(
        ReplaySample("observer", play(1, { setup(caller = 2, opener = 3, rules = table) })),
        // The chance of playing alone as the app keeps it, that is through a Float.
        ReplaySample(
            "hand", play(2, { hands -> setup(caller = 4, opener = 1, me = 3, myHand = hands[3], rules = table) }),
            EstimatorConfig.DEFAULT.copy(callerAlonePrior = 0.05f.toDouble()),
        ),
        ReplaySample("ruled-out", play(3, { hands ->
            val holder = holder(hands, "3C")
            setup(caller = (holder + 1) % 5, opener = 2, me = (holder + 2) % 5, rules = table).copy(iDontHaveCalledCard = true)
        })),
        ReplaySample("ruled-out-caller", play(4, { hands ->
            val caller = (holder(hands, "3C") + 3) % 5
            setup(caller = caller, opener = 4, me = caller).copy(iDontHaveCalledCard = true)
        })),
        ReplaySample("blind", play(6, { blindSetup(rules = table, me = 0).copy(opener = 2) })),
        ReplaySample("blind-ruled-out", GameRecord(Game.start(blindSetup(rules = table, me = 1).copy(opener = 3))).let { start ->
            cards("4D AD 2S 3D 7S").fold(start) { record, card -> record.play(card) }.declareSuit(Suit.COPPE).excludeCalledCard()
                .play(card("6D")).play(card("7D")).play(card("JD")).play(card("5S"))
        }),
        ReplaySample("blind-hand", play(7, { hands -> blindSetup(me = 1, myHand = hands[1]).copy(opener = 3) }, Suit.SPADE)),
        ReplaySample("blind-undeclared", GameRecord(Game.start(blindSetup().copy(opener = 4)).playAll("4D AD 2S 3D 7S"))),
        ReplaySample("solo", play(8, { hands -> setup(caller = holder(hands, "3C"), opener = 1, rules = table) }, soon = true)),
        ReplaySample("opener-corrected", corrected),
        ReplaySample("took-back", GameRecord(Game.start(setup(caller = 1, opener = 3, me = 0).copy(iDontHaveCalledCard = true)))
            .play(card("5D")).play(card("7D")).admitCalledCard().play(card("3C")).play(card("4D"))),
        // Few games need more deals than usual: this one is asked for more precision.
        ReplaySample(
            "more-deals", play(9, { hands -> setup(caller = 0, opener = 4, me = 2, myHand = hands[2]) }, cards = 15),
            EstimatorConfig.DEFAULT.copy(minEffectiveSamples = 4_700),
        ),
        ReplaySample("not-started", GameRecord(Game.start(setup(opener = 3)), isTest = true)),
    )
}

/** Writes the samples to a directory: run on Android, to be replayed on a PC. */
internal object WriteReplaySamples {
    @JvmStatic
    fun main(args: Array<String>) {
        val directory = File(args.single()).apply { mkdirs() }
        for (sample in replaySamples()) File(directory, "${sample.name}.json").writeText(GameExportCodec.encode(sample.export()))
    }
}
