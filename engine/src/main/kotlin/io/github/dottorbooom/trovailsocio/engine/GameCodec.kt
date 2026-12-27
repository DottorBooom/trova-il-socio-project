package io.github.dottorbooom.trovailsocio.engine

import java.io.StringReader
import java.io.StringWriter
import java.util.Properties

/** Turns a game into text and back, so that it can be saved. */
public object GameCodec {
    public fun encode(game: Game): String {
        val setup = game.setup
        val properties = Properties()
        setup.players.forEachIndexed { seat, name -> properties["player.$seat"] = name }
        properties["caller"] = setup.caller.toString()
        properties["called.rank"] = setup.calledRank.name
        setup.calledSuit?.let { properties["called.suit"] = it.name }
        properties["opener"] = setup.opener.toString()
        properties["target"] = setup.target.toString()
        setup.me?.let { properties["me"] = it.toString() }
        setup.myHand?.let { hand -> properties["hand"] = hand.joinToString(" ") { it.index.toString() } }
        if (setup.iDontHaveCalledCard) properties["me.ruledOut"] = "true"
        properties["rules.direction"] = setup.rules.direction.name
        properties["rules.blindFirstTrick"] = setup.rules.blindFirstTrick.name
        properties["rules.blindMinTarget"] = setup.rules.blindMinTarget.toString()
        properties["rules.trumpCountsInBlindTrick"] = setup.rules.trumpCountsInBlindTrick.toString()
        properties["rules.raiseOnlyOnTwo"] = setup.rules.raiseOnlyOnTwo.toString()
        properties["events"] = game.events.joinToString(" ", transform = ::encode)
        return StringWriter().also { properties.store(it, null) }.toString()
    }

    public fun encodeRecord(record: GameRecord): String {
        val properties = Properties().apply { load(StringReader(encode(record.game))) }
        properties["record.canonicalSeats"] = record.canonicalSeats.toString()
        properties["record.hasCorrections"] = record.hasCorrections.toString()
        properties["record.tookBackExclusion"] = record.tookBackExclusion.toString()
        properties["record.isTest"] = record.isTest.toString()
        record.id?.let { properties["record.id"] = it }
        record.startedAtEpochSec?.let { properties["record.startedAt"] = it.toString() }
        properties["record.millis"] = record.millis.joinToString(" ")
        return StringWriter().also { properties.store(it, null) }.toString()
    }

    /** Also reads what [encode] writes, which is all that older versions of the app saved. */
    public fun decodeRecord(text: String): GameRecord {
        val game = decode(text)
        val properties = Properties().apply { load(StringReader(text)) }
        fun flag(key: String) = properties.getProperty("record.$key")?.toBooleanStrict() ?: false
        return GameRecord(
            game = game,
            canonicalSeats = flag("canonicalSeats"),
            hasCorrections = flag("hasCorrections") || game.events.any { it is GameEvent.PlayerCorrected },
            tookBackExclusion = flag("tookBackExclusion"),
            isTest = flag("isTest"),
            id = properties.getProperty("record.id"),
            startedAtEpochSec = properties.getProperty("record.startedAt")?.toLong(),
            millis = words(properties.getProperty("record.millis").orEmpty()).map { it.toDouble() },
        )
    }

    /** Throws an [IllegalArgumentException] if [text] is not a valid saved game. */
    public fun decode(text: String): Game {
        val properties = Properties().apply { load(StringReader(text)) }
        fun optional(key: String): String? = properties.getProperty(key)
        fun required(key: String): String = requireNotNull(optional(key)) { "Missing $key" }
        val setup = GameSetup(
            players = List(PLAYER_COUNT) { required("player.$it") },
            caller = required("caller").toInt(),
            calledRank = Rank.valueOf(required("called.rank")),
            calledSuit = optional("called.suit")?.let(Suit::valueOf),
            opener = required("opener").toInt(),
            target = required("target").toInt(),
            me = optional("me")?.toInt(),
            myHand = optional("hand")?.let { hand -> words(hand).map { card(it) }.toSet() },
            rules = GameRules(
                direction = PlayDirection.valueOf(required("rules.direction")),
                blindFirstTrick = BlindFirstTrick.valueOf(required("rules.blindFirstTrick")),
                blindMinTarget = required("rules.blindMinTarget").toInt(),
                trumpCountsInBlindTrick = required("rules.trumpCountsInBlindTrick").toBooleanStrict(),
                raiseOnlyOnTwo = required("rules.raiseOnlyOnTwo").toBooleanStrict(),
            ),
            iDontHaveCalledCard = optional("me.ruledOut")?.toBooleanStrict() ?: false,
        )
        return Game.restore(setup, words(required("events")).map(::decodeEvent))
    }

    private fun encode(event: GameEvent): String = when (event) {
        is GameEvent.CardPlayed -> "card:${event.card.index}" + event.player?.let { ":$it" }.orEmpty()
        is GameEvent.SuitDeclared -> "suit:${event.suit.name}"
        is GameEvent.PlayerCorrected -> "player:${event.playIndex}:${event.player}"
    }

    private fun decodeEvent(text: String): GameEvent {
        val parts = text.split(":")
        fun part(index: Int) = requireNotNull(parts.getOrNull(index)) { "Incomplete event: $text" }
        return when (parts[0]) {
            "card" -> GameEvent.CardPlayed(card(part(1)), parts.getOrNull(2)?.toInt())
            "suit" -> GameEvent.SuitDeclared(Suit.valueOf(part(1)))
            "player" -> GameEvent.PlayerCorrected(part(1).toInt(), part(2).toInt())
            else -> throw IllegalArgumentException("Unknown event: $text")
        }
    }

    private fun words(text: String) = text.split(" ").filter { it.isNotEmpty() }

    private fun card(index: String): Card = requireNotNull(Card.DECK.getOrNull(index.toInt())) { "No such card: $index" }
}
