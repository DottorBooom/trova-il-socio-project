package io.github.dottorbooom.trovailsocio

import io.github.dottorbooom.trovailsocio.engine.BlindFirstTrick
import io.github.dottorbooom.trovailsocio.engine.Card
import io.github.dottorbooom.trovailsocio.engine.IllegalMove
import io.github.dottorbooom.trovailsocio.engine.PlayDirection
import io.github.dottorbooom.trovailsocio.engine.Rank
import io.github.dottorbooom.trovailsocio.engine.Suit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GameTextsTest {
    private val languages = listOf(ITALIAN_TEXTS, ENGLISH_TEXTS)

    /** The argument numbers and types of a text, such as "1$s". */
    private fun arguments(text: String) = Regex("%(\\d+\\$)?[^a-zA-Z%]*[a-zA-Z%]").findAll(text).map { it.value }.toSortedSet()

    @Test
    fun `both languages have the same texts`() {
        assertEquals(ENGLISH_TEXTS.names - ENGLISH_TEXTS.untranslatable, ITALIAN_TEXTS.names)
        assertEquals(ENGLISH_TEXTS.names.distinct(), ENGLISH_TEXTS.names)
        for ((name, italian) in ITALIAN_TEXTS.strings) {
            assertEquals(arguments(ENGLISH_TEXTS.strings.getValue(name)), arguments(italian), name)
        }
        for ((name, italian) in ITALIAN_TEXTS.plurals) {
            val expected = arguments(ENGLISH_TEXTS.plurals.getValue(name).getValue("other"))
            for (form in ENGLISH_TEXTS.plurals.getValue(name).values + italian.values) assertEquals(expected, arguments(form), name)
        }
        for (text in languages.flatMap { texts -> texts.strings.values + texts.plurals.values.flatMap { it.values } }) {
            // With an explicit position, a translation can change their order.
            assertTrue(arguments(text).all { '$' in it || it == "%%" }, text)
        }
    }

    @Test
    fun `cards have a name in each language`() {
        fun names(texts: Texts) = Rank.entries.associateWith(texts::rank) to Suit.entries.associateWith(texts::suit)
        val digits = mapOf(
            Rank.SEVEN to "7", Rank.SIX to "6", Rank.FIVE to "5", Rank.FOUR to "4", Rank.THREE to "3", Rank.TWO to "2",
        )
        assertEquals(
            digits + mapOf(Rank.ACE to "asso", Rank.KING to "re", Rank.KNIGHT to "cavallo", Rank.JACK to "fante") to
                mapOf(Suit.DENARI to "denari", Suit.COPPE to "coppe", Suit.SPADE to "spade", Suit.BASTONI to "bastoni"),
            names(ITALIAN_TEXTS),
        )
        assertEquals(
            digits + mapOf(Rank.ACE to "ace", Rank.KING to "king", Rank.KNIGHT to "knight", Rank.JACK to "jack") to
                mapOf(Suit.DENARI to "coins", Suit.COPPE to "cups", Suit.SPADE to "swords", Suit.BASTONI to "clubs"),
            names(ENGLISH_TEXTS),
        )
        for (texts in languages) {
            val deck = Suit.entries.flatMap { suit -> Rank.entries.map { Card(it, suit) } }
            assertEquals(40, deck.map(texts::card).toSet().size)
            assertEquals(10, Rank.entries.map(texts::mark).toSet().size)
        }
        val ace = Card(Rank.ACE, Suit.COPPE)
        val two = Card(Rank.TWO, Suit.DENARI)
        assertEquals(listOf("l'asso di coppe", "il 2 di denari"), listOf(ace, two).map(ITALIAN_TEXTS::theCard))
        assertEquals(listOf("the ace of cups", "the 2 of coins"), listOf(ace, two).map(ENGLISH_TEXTS::theCard))
    }

    @Test
    fun `names entered by the user are never translated`() {
        val names = listOf(defaultPlayerName(0), "Giocatore", "Giocatore 12", "Player 3", "Zoë = 1")
        assertEquals(names, ITALIAN_TEXTS.players(names))
        assertEquals(listOf("Player 1") + names.drop(1), ENGLISH_TEXTS.players(names))
    }

    @Test
    fun `every option and refusal has its own text`() {
        for (texts in languages) {
            assertEquals(2, PlayDirection.entries.map(texts::direction).toSet().size)
            assertEquals(3, BlindFirstTrick.entries.map(texts::blindFirstTrick).toSet().size)
            assertTrue(IllegalMove.entries.map(texts::refusal).toSet().size >= IllegalMove.entries.size - 1)
        }
    }

    @Test
    fun `one point is not plural`() {
        assertEquals(listOf("1 punto", "0 punti", "11 punti"), listOf(1, 0, 11).map(ITALIAN_TEXTS::points))
        assertEquals(listOf("1 point", "0 points", "11 points"), listOf(1, 0, 11).map(ENGLISH_TEXTS::points))
    }
}
