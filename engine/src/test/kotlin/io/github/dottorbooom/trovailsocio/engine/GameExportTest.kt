package io.github.dottorbooom.trovailsocio.engine

import io.github.dottorbooom.trovailsocio.engine.simulation.ReplaySample
import io.github.dottorbooom.trovailsocio.engine.simulation.readGames
import io.github.dottorbooom.trovailsocio.engine.simulation.replay
import io.github.dottorbooom.trovailsocio.engine.simulation.replaySamples
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GameExportTest {
    private companion object {
        /** Shared by all the tests: they take a while. */
        val exports: Map<String, GameExport> by lazy { replaySamples().associate { it.name to it.export() } }
    }

    @Test
    fun `every kind of game is read back as it was written`() {
        for ((name, export) in exports) {
            val text = GameExportCodec.encode(export)
            assertEquals(export, GameExportCodec.decode(text), name)
            assertEquals(text, GameExportCodec.encode(GameExportCodec.decode(text)), name)
        }
    }

    @Test
    fun `a replay gives the same probabilities, N and ESS, to the last bit`() {
        for ((name, export) in exports) {
            val report = replay(GameExportCodec.decode(GameExportCodec.encode(export)))
            assertTrue(report.mustBeExact, name)
            assertEquals(emptyList(), report.differentSteps, name)
            assertEquals(0.0, report.largestDifference, name)
        }
        // The samples must not be trivial.
        val estimates = exports.values.flatMap { export -> export.steps.map { it.estimate } }
        assertTrue(estimates.count { it.samples != null } > 150)
        assertTrue(estimates.any { (it.samples ?: 0) > EstimatorConfig.DEFAULT.shownSamples }, "N is never doubled")
    }

    /** Written by [WriteReplaySamples] on Android, whose maths library is another one. */
    @Test
    fun `games estimated on Android are repeated here to the last bit`() {
        val files = File(checkNotNull(javaClass.getResource("/replay")).toURI()).listFiles().orEmpty()
        assertEquals(exports.keys.map { "$it.json" }.toSet(), files.map { it.name }.toSet())
        for (file in files) assertTrue(replay(GameExportCodec.decode(file.readText())).isExact, file.name)
    }

    @Test
    fun `a replay notices the smallest change, and forgives older games`() {
        val export = exports.getValue("hand")
        val step = export.steps[6]
        val nudged = step.estimate.holderProbabilities.map { if (it > 0) Math.nextUp(it) else it }
        val altered = export.copy(steps = export.steps.toMutableList().also { it[6] = step.copy(estimate = step.estimate.copy(holderProbabilities = nudged)) })
        assertEquals(listOf(6), replay(altered).differentSteps)
        assertTrue(replay(altered).isFailure)
        assertTrue(replay(export.copy(seed = 1)).isFailure)

        val record = replaySamples().single { it.name == "hand" }.record
        val older = replay(ReplaySample("older", record.copy(canonicalSeats = false)).export())
        assertFalse(older.isExact)
        assertFalse(older.isFailure)
        assertTrue(older.largestDifference in 1e-6..0.05, "${older.largestDifference}")
    }

    @Test
    fun `the outcome says who had the called card and how it is known`() {
        val solo = exports.getValue("solo")
        assertEquals(solo.game.setup.caller, solo.holder)
        assertContains(GameExportCodec.encode(solo), Regex("\"isSolo\": true,\\s+\"partnerSeat\": null,\\s+\"source\": \"called_card_played\""))
        assertNull(exports.getValue("opener-corrected").holder)
        assertContains(GameExportCodec.encode(exports.getValue("blind-undeclared")), "\"source\": \"unknown\"")

        // Seat 1 of the app's list, while seat 3 led.
        val record = GameRecord(Game.start(setup(opener = 3)).playAll("5D 7D"), id = "x", startedAtEpochSec = 5)
        val timeline = EstimateTimeline(PartnerEstimator(), canonicalSeats = true).updateTimed(record.game)
        val declared = GameExport.of(record, timeline, EstimatorConfig.DEFAULT, 0, "1", "2", declaredHolder = 1)
        assertEquals(listOf(3, OutcomeSource.DECLARED_AT_END), listOf(declared.holder, declared.source))
        assertEquals(declared, GameExportCodec.decode(GameExportCodec.encode(declared)))
        // The answer can be changed later, but not against the plays.
        assertEquals(listOf(null, OutcomeSource.UNKNOWN), declared.declareHolder(null).let { listOf(it.holder, it.source) })
        assertTrue(GameExportCodec.encode(declared.declareHolder(declared.game.setup.caller)).contains("\"isSolo\": true"))
        assertFailsWith<IllegalArgumentException> { solo.declareHolder(null) }
        assertFailsWith<IllegalArgumentException> { exports.getValue("ruled-out-caller").copy(holder = null, source = OutcomeSource.UNKNOWN) }
    }

    @Test
    fun `nothing has to be declared if my own hand has the called card`() {
        val hand = cards("3C 6D 3D 6S 7S JS KS 4B").toSet()
        val record = GameRecord(Game.start(setup(opener = 3, me = 2, myHand = hand)).playAll("5D 7D"))
        val timeline = EstimateTimeline(PartnerEstimator(), canonicalSeats = true).updateTimed(record.game)
        val export = GameExport.of(record, timeline, EstimatorConfig.DEFAULT, 0, "1", "2")
        assertEquals(listOf(4, OutcomeSource.DECLARED_AT_END), listOf(export.holder, export.source))
    }

    @Test
    fun `games made with other maths are told apart`() {
        val other = GameExportCodec.decode(GameExportCodec.encode(exports.getValue("took-back").copy(engineMath = "portable-0")))
        assertEquals("portable-0", other.engineMath)
        assertFalse(replay(other).mustBeExact)
    }

    @Test
    fun `a whole archive is read from one file`() {
        val file = File.createTempFile("games", ".zip")
        try {
            ZipOutputStream(file.outputStream()).use { zip ->
                for (name in listOf("took-back", "blind-undeclared")) {
                    zip.putNextEntry(ZipEntry("$name.json"))
                    zip.write(GameExportCodec.encode(exports.getValue(name)).encodeToByteArray())
                }
            }
            val games = readGames(file)
            assertEquals(listOf("took-back.json", "blind-undeclared.json"), games.map { it.first })
            assertEquals(exports.getValue("took-back"), GameExportCodec.decode(games.first().second))
        } finally {
            file.delete()
        }
    }

    @Test
    fun `what the user said about the called card is told`() {
        fun told(name: String) = exports.getValue(name).record.let { listOf(it.game.setup.iDontHaveCalledCard, it.tookBackExclusion) }
        assertEquals(listOf(true, false), told("ruled-out"))
        assertEquals(listOf(true, false), told("ruled-out-caller"))
        assertEquals(listOf(false, true), told("took-back"))
        assertEquals(listOf(false, false), told("observer"))
    }

    @Test
    fun `no names, and no trace of the real seats`() {
        val texts = (0 until PLAYER_COUNT).map { shift ->
            val setup = setup(caller = (1 + shift) % 5, opener = (3 + shift) % 5, me = shift)
                .copy(players = List(5) { "Name${(it - shift).mod(5)}" })
            val record = GameRecord(Game.start(setup).playAll("5D 7D JD 2D 4D 6S"))
            val fast = EstimatorConfig.DEFAULT.copy(shownSamples = 250, publicSamples = 250)
            val timeline = EstimateTimeline(PartnerEstimator(fast), canonicalSeats = true).updateTimed(record.game).map { it.copy(millis = 1.0) }
            GameExportCodec.encode(GameExport.of(record, timeline, fast, 0, "1", "2"))
        }
        assertEquals(1, texts.toSet().size)
        assertFalse("Name" in texts.first())
        for (name in NAMES) for (export in exports.values) assertFalse(name in GameExportCodec.encode(export))
    }

    @Test
    fun `wrong files are refused with a reason`() {
        val text = GameExportCodec.encode(exports.getValue("hand"))
        fun refused(reason: String, change: (String) -> String) {
            val changed = change(text)
            assertNotEquals(text, changed, reason)
            val error = assertFailsWith<IllegalArgumentException>(reason) { GameExportCodec.decode(changed) }
            assertContains(error.message.orEmpty(), reason)
        }
        refused("Unsupported schemaVersion: 2") { it.replace("\"schemaVersion\": 1", "\"schemaVersion\": 2") }
        refused("ends too early") { it.dropLast(20) }
        refused("after the end") { "$it{}" }
        refused("target is missing") { it.replace("\"target\"", "\"goal\"") }
        refused("seed is wrong") { it.replace("\"seed\": 0", "\"seed\": 0.5") }
        refused("No such card") { it.replaceFirst(Regex("\"card\": \"..\""), "\"card\": \"9D\"") }
        val cards = Regex("\"card\": \"(..)\"").findAll(text).map { it.groupValues[1] }.toList()
        refused("CARD_ALREADY_PLAYED") { it.replace("\"card\": \"${cards[1]}\"", "\"card\": \"${cards[0]}\"") }
        refused("not in order") { it.replace("\"step\": 3,", "\"step\": 4,") }
        refused("not canonical") { it.replaceFirst("\"G1\"", "\"Anna\"") }
        refused("percentages shown") { it.replaceFirst(Regex("\"shown\": \\[\"[0-9]+%"), "\"shown\": [\"99%") }
        refused("contradicts the plays") { it.replace("called_card_played", "declared_at_end") }
        refused("isComplete contradicts") { it.replace("\"isComplete\": true", "\"isComplete\": false") }
        refused("Missing setting: cost.trump") { it.replace("\"cost.trump\"", "\"cost.other\"") }
        refused("is repeated") { it.replace("\"isTest\"", "\"seed\"") }
    }

    @Test
    fun `the settings are all there, by their names in the properties file`() {
        val config = EstimatorConfig.DEFAULT.copy(callerAlonePrior = 0.05f.toDouble())
        assertEquals(config, EstimatorConfig.of(config.settings().mapValues { it.value.toString() }))
        val file = java.util.Properties().apply { load(EstimatorConfig::class.java.getResourceAsStream("/estimator.properties")) }
        assertEquals(file.stringPropertyNames(), config.settings().keys)
        assertEquals(config, exports.getValue("hand").config)
    }
}
