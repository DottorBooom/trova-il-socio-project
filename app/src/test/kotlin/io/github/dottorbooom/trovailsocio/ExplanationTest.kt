package io.github.dottorbooom.trovailsocio

import io.github.dottorbooom.trovailsocio.engine.Card
import io.github.dottorbooom.trovailsocio.engine.EstimateTimeline
import io.github.dottorbooom.trovailsocio.engine.EstimatorConfig
import io.github.dottorbooom.trovailsocio.engine.Game
import io.github.dottorbooom.trovailsocio.engine.GameSetup
import io.github.dottorbooom.trovailsocio.engine.PartnerEstimate
import io.github.dottorbooom.trovailsocio.engine.PartnerEstimator
import io.github.dottorbooom.trovailsocio.engine.Play
import io.github.dottorbooom.trovailsocio.engine.PlayEffect
import io.github.dottorbooom.trovailsocio.engine.Rank
import io.github.dottorbooom.trovailsocio.engine.Shift
import io.github.dottorbooom.trovailsocio.engine.ShiftKind
import io.github.dottorbooom.trovailsocio.engine.Suit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExplanationTest {
    private val names = listOf("Io", "Elena", "Dario", "Carla", "Bruno")
    private val me = 0
    private val elena = 1
    private val dario = 2
    private val carla = 3
    private val bruno = 4
    private val config = EstimatorConfig.DEFAULT.copy(shownSamples = 500, publicSamples = 250)

    /** Bruno calls the ace of coppe, Carla opens, then Dario, Elena, Io and Bruno; Dario has the ace. */
    private val openPlays = "5D 7D JD 2D 4D 6S 7S 5C 4B AD 6B JB KB AB 5B JS KS 7C 2C 4S 2S 3S"
    private val myHand = cards("3D 6D 2D JC KS 7S 5B HB").toSet()

    private fun setup(user: Int? = me, hand: Set<Card>? = null, ruledOut: Boolean = false) = GameSetup(
        names, caller = bruno, Rank.ACE, Suit.COPPE, opener = carla, me = user, myHand = hand, iDontHaveCalledCard = ruledOut,
    )

    private fun cards(text: String) = text.split(" ").map { name ->
        val ranks = mapOf(
            'A' to Rank.ACE, '3' to Rank.THREE, 'K' to Rank.KING, 'H' to Rank.KNIGHT, 'J' to Rank.JACK,
            '7' to Rank.SEVEN, '6' to Rank.SIX, '5' to Rank.FIVE, '4' to Rank.FOUR, '2' to Rank.TWO,
        )
        Card(ranks.getValue(name[0]), Suit.entries.single { it.name[0] == name[1] })
    }

    private fun Game.playAll(text: String) = cards(text).fold(this) { game, card -> game.play(card) }

    private fun Game.explainAll(): List<Explanation> {
        val timeline = EstimateTimeline(PartnerEstimator(config)).update(this)
        return names.indices.map { ITALIAN_TEXTS.explain(this, timeline, it) }
    }

    @Test
    fun `nothing to explain before the first card`() {
        assertEquals(List(5) { Explanation(null, emptyList()) }, Game.start(setup(user = null)).explainAll())
        assertEquals("Hai indicato di non avere la carta chiamata.", Game.start(setup(ruledOut = true)).explainAll()[me].certainty)
        assertEquals("La carta chiamata non è nella tua mano.", Game.start(setup(hand = myHand)).explainAll()[me].certainty)
    }

    @Test
    fun `before the reveal changes are split into their causes`() {
        for (setup in listOf(setup(user = null), setup(), setup(hand = myHand), setup(ruledOut = true))) {
            val explanations = Game.start(setup).playAll(openPlays).explainAll()
            val shifts = explanations.flatMap { it.shifts }
            assertTrue(shifts.isNotEmpty())
            assertTrue(shifts.none { "certo" in it || "al buio" in it }, shifts.toString())
            assertTrue(shifts.any { "ha una carta in meno" in it && "giocata)" in it }, shifts.toString())
            assertTrue(explanations.filterIndexed { seat, _ -> seat != me }.all { it.certainty == null })
        }
    }

    @Test
    fun `cards of my known hand only have an indirect effect`() {
        val game = Game.start(setup(hand = myHand)).playAll(openPlays)
        val mine = game.explainAll().flatMap { it.shifts }.filter { it.startsWith("Io ") }
        assertTrue(mine.all { it.endsWith("(effetto indiretto)") }, mine.toString())
    }

    @Test
    fun `after the reveal the certainty comes first and the earlier hints stay`() {
        val explanations = Game.start(setup(hand = myHand)).playAll("$openPlays AC").explainAll()
        assertEquals("Ha giocato la carta chiamata: è certo.", explanations[dario].certainty)
        assertTrue(explanations[dario].shifts.first().let { "asso di coppe" in it && it.endsWith("(certo)") })
        assertTrue(explanations[dario].shifts.size > 1)
        assertNull(explanations[elena].certainty)
        assertTrue(explanations[elena].shifts.none { it.startsWith("Dario ha giocato la carta") })
        assertEquals("La carta chiamata non è nella tua mano.", explanations[me].certainty)
    }

    @Test
    fun `a caller alone is explained like everybody else`() {
        val shown = Game.start(setup(user = null)).playAll("5D 7D JD 2D AC").explainAll()
        assertEquals("Ha giocato la carta chiamata: è certo.", shown[bruno].certainty)
        assertTrue(shown[bruno].shifts.first().endsWith("(certo)"))
        assertTrue(shown.filterIndexed { seat, _ -> seat != bruno }.all { it.certainty == null })
        val mine = Game.start(setup(user = bruno, hand = cards("AC 3C KC HC JC 7C 6C 5C").toSet())).playAll("5D 7D").explainAll()
        assertEquals(Explanation("La carta chiamata è nella tua mano.", emptyList()), mine[bruno])
        val notAlone = Game.start(setup(user = bruno, ruledOut = true)).playAll("5D 7D").explainAll()
        assertEquals(Explanation("Hai indicato di non avere la carta chiamata.", emptyList()), notAlone[bruno])
    }

    @Test
    fun `a blind trick is told as such, and its end as a declaration`() {
        fun blind(hand: Set<Card>? = null) =
            Game.start(GameSetup(names, caller = bruno, Rank.TWO, calledSuit = null, opener = carla, target = 70, me = me, myHand = hand))
        val undeclared = blind().playAll("5D 2S 3D 6D 7D")
        val before = undeclared.explainAll().flatMap { it.shifts }
        assertTrue(before.isNotEmpty() && before.none { "dichiarato" in it }, before.toString())
        assertTrue(before.all { " al buio: " in it }, before.toString())

        val revealed = undeclared.declareSuit(Suit.SPADE).explainAll()[dario]
        assertEquals("Ha giocato la carta chiamata: è certo.", revealed.certainty)
        assertTrue(revealed.shifts.first().startsWith("Bruno ha dichiarato spade dopo la presa al buio: +"))
        assertTrue(revealed.shifts.first().endsWith("(certo)"))

        val open = undeclared.declareSuit(Suit.COPPE).explainAll()[dario].shifts
        assertTrue(open.any { it.startsWith("Bruno ha dichiarato coppe") && "certo" !in it }, open.toString())

        // A two in my hand may still be the called one, until the suit is declared.
        val handWithTwo = cards("2B 6D 3C 4S 5S 6S 7S JS").toSet()
        assertNull(blind(handWithTwo).playAll("5D 2S 3D 6D 7D").explainAll()[me].certainty)
    }

    @Test
    fun `the same causes are told in English`() {
        val game = Game.start(setup(hand = myHand)).playAll("$openPlays AC")
        val timeline = EstimateTimeline(PartnerEstimator(config)).update(game)
        for (seat in names.indices) {
            val italian = ITALIAN_TEXTS.explain(game, timeline, seat)
            val english = ENGLISH_TEXTS.explain(game, timeline, seat)
            assertEquals(italian.certainty == null, english.certainty == null)
            assertEquals(italian.shifts.size, english.shifts.size)
            // The figures are the same, in the same order, written the way each language does.
            val figure = Regex("[+−]?\\d+[.,]\\d%")
            fun figures(texts: List<String>) = texts.map { text -> figure.findAll(text).map { it.value.replace(',', '.') }.toList() }
            assertEquals(figures(italian.shifts), figures(english.shifts))
        }
        val shown = ENGLISH_TEXTS.explain(game, timeline, dario)
        assertEquals("Played the called card: this is certain.", shown.certainty)
        assertTrue(shown.shifts.first().let { "ace of cups" in it && it.endsWith("(certain)") }, shown.shifts.first())
    }

    @Test
    fun `changes are split into their causes in both languages`() {
        val play = Play(carla, Card(Rank.FIVE, Suit.DENARI))
        fun shift(slot: Double, info: Double, kind: ShiftKind = ShiftKind.EVIDENCE) =
            Shift(0, play, PlayEffect.LEADS, false, slot + info, slot, info, kind)
        fun check(shift: Shift, seat: Int, italian: String, english: String) {
            assertEquals(italian, ITALIAN_TEXTS.change(shift, names, seat))
            assertEquals(english, ENGLISH_TEXTS.change(shift, names, seat))
        }
        check(
            shift(-0.028, -0.022), carla,
            "−5,0% (−2,8% ha una carta in meno, −2,2% giocata)", "−5.0% (−2.8% for having one card fewer, −2.2% for the card played)",
        )
        check(
            shift(0.01, 0.02), elena,
            "+3,0% (+1,0% Carla ha una carta in meno, +2,0% giocata)", "+3.0% (+1.0% because Carla has one card fewer, +2.0% for the card played)",
        )
        check(shift(0.0, 0.04), carla, "+4,0%", "+4.0%")
        check(shift(0.0, 0.04), elena, "+4,0% (effetto indiretto)", "+4.0% (indirect effect)")
        check(shift(0.0, -0.07, ShiftKind.CERTAINTY), elena, "−7,0% (certo)", "−7.0% (certain)")
        check(
            shift(-0.02, 0.0199), carla,
            "0,0% (−2,0% ha una carta in meno, +2,0% giocata)", "0.0% (−2.0% for having one card fewer, +2.0% for the card played)",
        )
        check(
            shift(-0.03, -0.04).copy(isBlind = true, declaredSuit = Suit.COPPE), carla,
            "−7,0% (−3,0% Carla ha una carta in meno, −4,0% dichiarazione)", "−7.0% (−3.0% because Carla has one card fewer, −4.0% for the suit declared)",
        )
    }

    @Test
    fun `the details of an estimate are short`() {
        val sampled = PartnerEstimate(0, List(5) { 0.2 }, effectiveSamples = 3120.4, samples = 5000)
        assertEquals("Ultima stima: 310 ms · N 5.000 · ESS 3.120", ITALIAN_TEXTS.estimateDetails(309.7, sampled))
        assertEquals("Last estimate: 310 ms · N 5,000 · ESS 3,120", ENGLISH_TEXTS.estimateDetails(309.7, sampled))
        val exact = PartnerEstimate(0, List(5) { 0.2 }, null)
        assertEquals("Ultima stima: meno di 1 ms · nessuna simulazione", ITALIAN_TEXTS.estimateDetails(0.2, exact))
    }
}
