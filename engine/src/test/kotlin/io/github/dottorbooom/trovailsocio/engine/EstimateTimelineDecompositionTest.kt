package io.github.dottorbooom.trovailsocio.engine

import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EstimateTimelineDecompositionTest {
    private val config = EstimatorConfig.DEFAULT.copy(shownSamples = 250, publicSamples = 250, minEffectiveSamples = 20)
    private val names = listOf("Io", "Elena", "Dario", "Carla", "Bruno")
    private val elena = 1
    private val dario = 2
    private val carla = 3

    /** The game of [RegressionExampleGameTest]. */
    private val example = "5D 7D JD 2D 4D 6S 7S 5C 4B AD 6B JB KB AB 5B JS KS 7C 2C 4S 2S 3S AC".let { plays ->
        val hand = cards("3D 6D 2D JC KS 7S 5B HB").toSet()
        Game.start(GameSetup(names, caller = 4, Rank.ACE, Suit.COPPE, opener = carla, me = 0, myHand = hand)).playAll(plays)
    }
    private val timeline = EstimateTimeline(PartnerEstimator(config)).update(example)

    private fun assertAddsUp(shift: Shift) = assertEquals(shift.delta, shift.slotDelta + shift.infoDelta, 1e-9)

    @Test
    fun `having one card less explains part of the first change`() {
        val first = example.shifts(timeline, carla).first()
        assertAddsUp(first)
        // From 31.67% with eight unknown cards each, to seven for Carla.
        assertEquals(-0.0282, first.slotDelta, 5e-5)
        val other = example.shifts(timeline, elena).first()
        assertTrue(other.slotDelta > 0)
    }

    @Test
    fun `the parts always add up, in blind games too`() {
        val random = Random(4)
        val hands = deal(random)
        val blind = playOut(Game.start(blindSetup(me = 3, myHand = hands[3])), hands, Suit.SPADE, random).last()
        for (game in listOf(example, blind)) {
            val estimates = EstimateTimeline(PartnerEstimator(config)).update(game)
            for (seat in 0 until PLAYER_COUNT) game.shifts(estimates, seat).forEach(::assertAddsUp)
            for (play in game.plays.indices) {
                assertEquals(0.0, (0 until PLAYER_COUNT).sumOf { game.shifts(estimates, it)[play].slotDelta }, 1e-9)
            }
        }
    }

    @Test
    fun `cards from my known hand are not places where the called one may hide`() {
        example.shifts(timeline, dario).filter { it.play.player == 0 }.forEach { assertEquals(0.0, it.slotDelta) }
    }

    @Test
    fun `showing the called card is a certainty and comes first`() {
        val shifts = example.biggestShifts(timeline, dario, limit = 30)
        val certain = shifts.first()
        assertEquals(ShiftKind.CERTAINTY, certain.kind)
        assertEquals(card("AC"), certain.play.card)
        assertEquals(0.0, certain.slotDelta)
        assertEquals(certain.delta, certain.infoDelta)
        val evidence = shifts.drop(1)
        assertTrue(evidence.all { it.kind == ShiftKind.EVIDENCE && abs(it.infoDelta) >= 0.015 })
        assertEquals(evidence.sortedByDescending { abs(it.infoDelta) }, evidence)
    }

    @Test
    fun `changes are described in Italian`() {
        val play = Play(carla, card("5D"))
        fun shift(slot: Double, info: Double, kind: ShiftKind = ShiftKind.EVIDENCE) =
            Shift(0, play, PlayEffect.LEADS, false, slot + info, slot, info, kind)
        assertEquals("−5,0% (−2,8% ha una carta in meno, −2,2% giocata)", shift(-0.028, -0.022).describeChange(names, carla))
        assertEquals("+3,0% (+1,0% Carla ha una carta in meno, +2,0% giocata)", shift(0.01, 0.02).describeChange(names, elena))
        assertEquals("+4,0%", shift(0.0, 0.04).describeChange(names, carla))
        assertEquals("+4,0% (effetto indiretto)", shift(0.0, 0.04).describeChange(names, elena))
        assertEquals("−7,0% (certo)", shift(0.0, -0.07, ShiftKind.CERTAINTY).describeChange(names, elena))
        assertEquals("0,0% (−2,0% ha una carta in meno, +2,0% giocata)", shift(-0.02, 0.0199).describeChange(names, carla))
        val declared = shift(-0.03, -0.04).copy(isBlind = true, declaredSuit = Suit.COPPE)
        assertEquals("−7,0% (−3,0% Carla ha una carta in meno, −4,0% dichiarazione)", declared.describeChange(names, carla))
    }

    @Test
    fun `after a blind trick the change is put down to the declaration, not to the fifth card`() {
        val blind = Game.start(blindSetup()).playAll("4D AD 2S 3D 7S")
        fun shiftsOf(game: Game, seat: Int) = game.shifts(EstimateTimeline(PartnerEstimator(config)).update(game), seat)
        assertEquals(listOf(true, null), shiftsOf(blind, 2).last().let { listOf(it.isBlind, it.declaredSuit) })
        val revealed = shiftsOf(blind.declareSuit(Suit.SPADE).playAll("KD"), 2)
        assertEquals(listOf(null, null, null, null, Suit.SPADE, null), revealed.map { it.declaredSuit })
        assertEquals(listOf(true, true, true, true, true, false), revealed.map { it.isBlind })
        assertEquals(ShiftKind.CERTAINTY, revealed[4].kind)
        val open = shiftsOf(blind.declareSuit(Suit.COPPE), 2)
        assertEquals(ShiftKind.EVIDENCE, open[4].kind)
        assertTrue(example.shifts(timeline, carla).none { it.isBlind || it.declaredSuit != null })
    }
}
