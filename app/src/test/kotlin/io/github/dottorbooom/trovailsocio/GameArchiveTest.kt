package io.github.dottorbooom.trovailsocio

import io.github.dottorbooom.trovailsocio.engine.Card
import io.github.dottorbooom.trovailsocio.engine.EstimateTimeline
import io.github.dottorbooom.trovailsocio.engine.EstimatorConfig
import io.github.dottorbooom.trovailsocio.engine.Game
import io.github.dottorbooom.trovailsocio.engine.GameExport
import io.github.dottorbooom.trovailsocio.engine.GameExportCodec
import io.github.dottorbooom.trovailsocio.engine.GameRecord
import io.github.dottorbooom.trovailsocio.engine.GameSetup
import io.github.dottorbooom.trovailsocio.engine.PartnerEstimator
import io.github.dottorbooom.trovailsocio.engine.Rank
import io.github.dottorbooom.trovailsocio.engine.Suit
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.ZoneOffset
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GameArchiveTest {
    @TempDir
    lateinit var directory: File

    private val names = listOf("Zoë = 1", "Anna", "Bruno", "Carla\\", "Dario")

    private fun export(id: String, ended: Long, holder: Int? = null): GameExport {
        val setup = GameSetup(names, caller = 1, Rank.ACE, Suit.COPPE, opener = 0)
        val game = Suit.entries.map { Card(Rank.FOUR, it) }.plus(Card(Rank.FIVE, Suit.DENARI)).fold(Game.start(setup)) { game, card -> game.play(card) }
        val config = EstimatorConfig.DEFAULT.copy(shownSamples = 250, publicSamples = 250)
        val timeline = EstimateTimeline(PartnerEstimator(config), canonicalSeats = true).updateTimed(game)
        return GameExport.of(GameRecord(game, id = id, startedAtEpochSec = 1_798_372_800), timeline, config, 0, "1.2.3", "abc", holder, ended)
    }

    private fun GameArchive.ids() = load().map { it.export.record.id }

    @Test
    fun `games come back as they were, the latest first`() {
        val archive = GameArchive(directory)
        assertEquals(emptyList(), archive.load())
        val first = archive.add(names, export("first", 100))
        val second = archive.add(names, export("second", 2_000))
        assertEquals(listOf(second, first), archive.load())
        assertEquals(names, archive.load().first().names)
    }

    @Test
    fun `the oldest games make room for the new ones`() {
        val archive = GameArchive(directory, limit = 3)
        for (n in 1..5) archive.add(names, export("game$n", n * 100L))
        assertEquals(listOf("game5", "game4", "game3"), archive.ids())
        // A game just closed stays, even if the clock was moved back.
        archive.add(names, export("past", 1))
        assertEquals(listOf("game5", "game4", "past"), archive.ids())
    }

    @Test
    fun `a game closed twice is kept once`() {
        val archive = GameArchive(directory)
        archive.add(names, export("same", 100))
        archive.add(names, export("same", 101, holder = 2))
        assertEquals(listOf<Int?>(2), archive.load().map { it.export.holder })
    }

    @Test
    fun `answers can be changed, and games deleted`() {
        val archive = GameArchive(directory)
        val game = archive.add(names, export("one", 100))
        archive.add(names, export("two", 200))
        assertEquals("Socio sconosciuto", ITALIAN_TEXTS.outcome(game))
        archive.update(game.copy(export = game.export.declareHolder(4)))
        assertEquals("Socio: Dario (indicato da te)", ITALIAN_TEXTS.outcome(archive.load().last()))
        archive.update(game.copy(export = game.export.declareHolder(1)))
        assertEquals("Anna era da solo (indicato da te)", ITALIAN_TEXTS.outcome(archive.load().last()))
        archive.delete(game)
        assertEquals(listOf<String?>("two"), archive.ids())
        archive.deleteAll()
        assertEquals(emptyList(), archive.load())
    }

    @Test
    fun `an unreadable file does not hide the others`() {
        val archive = GameArchive(directory)
        val game = archive.add(names, export("good", 100))
        File(directory, "000000000200-bad.game").writeText("export=hello")
        File(directory, "000000000300-half.game.tmp").writeText("")
        assertEquals(listOf(game), archive.load())
    }

    @Test
    fun `the zip has every game and no names`() {
        val games = listOf(export("0123456789", 1), export("abcdefghij", 2))
        val bytes = ByteArrayOutputStream().also { writeZip(games, it) }.toByteArray()
        val entries = ZipInputStream(bytes.inputStream()).use { zip ->
            generateSequence { zip.nextEntry }.map { it.name to zip.readBytes().decodeToString() }.toList()
        }
        assertEquals(listOf("001-partita-01234567.json", "002-partita-abcdefgh.json"), entries.map { it.first })
        assertEquals(games, entries.map { GameExportCodec.decode(it.second) })
        for (name in names) assertTrue(entries.none { name in it.second })
    }

    @Test
    fun `an archived game is described in both languages`() {
        val game = ArchivedGame("x", names, export("x", 5).let { it.copy(record = it.record.copy(isTest = true, hasCorrections = true)) })
        assertEquals("Anna chiama asso di coppe · 61", ITALIAN_TEXTS.call(game))
        assertEquals("Anna calls the ace of cups · 61", ENGLISH_TEXTS.call(game))
        assertEquals(listOf("interrotta", "corretta", "prova"), ITALIAN_TEXTS.notes(game))
        assertEquals(3, ENGLISH_TEXTS.notes(game).size)
        assertTrue(ITALIAN_TEXTS.date(game, ZoneOffset.UTC).startsWith("27 dic"), ITALIAN_TEXTS.date(game, ZoneOffset.UTC))
        assertTrue(ENGLISH_TEXTS.date(game, ZoneOffset.UTC).startsWith("27 Dec"), ENGLISH_TEXTS.date(game, ZoneOffset.UTC))
        assertFalse("null" in ITALIAN_TEXTS.date(game))
    }

    @Test
    fun `files do not depend on the language`() {
        // Made once: it also holds how long each estimate took.
        val export = export("0123456789", 100, holder = 2)
        fun files(locale: Locale): List<Any> {
            val before = Locale.getDefault()
            Locale.setDefault(locale)
            try {
                val zip = ByteArrayOutputStream().also { writeZip(listOf(export), it) }.toByteArray()
                val entry = ZipInputStream(zip.inputStream()).use { it.nextEntry!!.name to it.readBytes().decodeToString() }
                val archived = GameArchive(File(directory, locale.toLanguageTag())).add(names, export)
                return listOf(GameExportCodec.encode(export), export.fileName, entry, archived.fileName)
            } finally {
                Locale.setDefault(before)
            }
        }
        val italian = files(Language.ITALIAN.locale)
        assertEquals(italian, files(Language.ENGLISH.locale))
        // A language that writes numbers with other digits.
        assertEquals(italian, files(Locale.forLanguageTag("ar-EG")))
    }
}
