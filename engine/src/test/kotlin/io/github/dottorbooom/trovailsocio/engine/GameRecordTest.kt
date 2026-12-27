package io.github.dottorbooom.trovailsocio.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GameRecordTest {
    private val fast = EstimatorConfig.DEFAULT.copy(shownSamples = 250, publicSamples = 250, minEffectiveSamples = 20)

    private fun GameRecord.playAll(text: String) = cards(text).fold(this) { record, card -> record.play(card) }

    private fun blind(me: Int? = 2, hand: Set<Card>? = null) = GameRecord(Game.start(blindSetup(me = me, myHand = hand)))

    @Test
    fun `after a blind trick the user can say they lack the called card, once it is known`() {
        val trick = blind().playAll("4D AD 2S 3D 7S")
        assertFalse(trick.canAskExclusion)
        val declared = trick.declareSuit(Suit.COPPE)
        assertTrue(declared.canAskExclusion)
        val excluded = declared.excludeCalledCard()
        assertFalse(excluded.canAskExclusion)
        assertFalse(excluded.hasCorrections)
        assertEquals(setOf(0, 1, 3, 4), excluded.game.partnerKnowledge.possibleHolders)
        assertFalse(declared.play(card("KD")).canAskExclusion)
        // Nothing to ask: I played it, I only watch, I entered my hand, or the trick was not blind.
        assertFalse(trick.declareSuit(Suit.SPADE).canAskExclusion)
        assertFalse(blind(me = null).playAll("4D AD 2S 3D 7S").declareSuit(Suit.COPPE).canAskExclusion)
        val hand = cards("2S 3C 6D JD KD HD 4S 4B").toSet()
        assertFalse(blind(hand = hand).playAll("4D AD 2S 3D 7S").declareSuit(Suit.COPPE).canAskExclusion)
        assertFalse(GameRecord(Game.start(setup(me = 2))).playAll("4D AD 2S 3D 7S").canAskExclusion)
    }

    @Test
    fun `that answer is private, and for a caller it excludes playing alone`() {
        for (me in listOf(2, 0)) {
            val declared = blind(me).playAll("4D AD 2S 3D 7S").declareSuit(Suit.COPPE)
            val on = PartnerEstimator(fast)
            val off = PartnerEstimator(fast)
            val more = "KD HD JD 6D 5D"
            val shown = on.estimate(declared.excludeCalledCard().playAll(more).game)
            assertTrue(off.estimate(declared.playAll(more).game).holderProbabilities[me] > 0)
            assertEquals(0.0, shown.holderProbabilities[me])
            assertEquals(off.publicBeliefs(), on.publicBeliefs())
            assertEquals(5, on.publicBeliefs().count { it != null })
        }
    }

    @Test
    fun `it can be contradicted, taken back, and does not outlive the declaration`() {
        val excluded = blind().playAll("4D AD 2S 3D 7S").declareSuit(Suit.COPPE).excludeCalledCard()
        val turn = generateSequence(excluded to 0) { (record, n) -> record.play(cards("KD HD JD 6D 5D")[n]) to n + 1 }
            .first { (record, _) -> record.game.currentPlayer == 2 }.first
        assertIllegal(IllegalMove.CALLED_CARD_RULED_OUT) { turn.play(card("2C")) }
        val admitted = turn.admitCalledCard()
        assertTrue(admitted.hasCorrections && admitted.tookBackExclusion)
        assertEquals(2, admitted.play(card("2C")).game.partnerKnowledge.holder)

        val undeclared = excluded.undo()
        assertFalse(undeclared.game.setup.iDontHaveCalledCard)
        assertEquals(2, undeclared.declareSuit(Suit.SPADE).game.partnerKnowledge.holder)
        assertTrue(undeclared.declareSuit(Suit.COPPE).canAskExclusion)
    }

    @Test
    fun `the first time of each estimate is kept until it has to be computed again`() {
        fun GameRecord.timed() = copy(millis = List(game.plays.size + 1) { it + 1.0 })
        val record = GameRecord(Game.start(setup(opener = 3))).playAll("5D 7D JD").timed()
        assertEquals(listOf(1.0, 2.0, 3.0, 4.0), record.play(card("2D")).millis)
        assertEquals(listOf(1.0, 2.0, 3.0), record.undo().millis)
        assertEquals(listOf(1.0, 2.0), record.correctPlayer(1, 2).millis)
        assertEquals(emptyList(), record.correctPlayer(0, 2).millis)
        val blind = blind().playAll("4D AD 2S 3D 7S").timed()
        assertEquals(5, blind.declareSuit(Suit.COPPE).millis.size)
        assertEquals(emptyList(), blind.declareSuit(Suit.COPPE).excludeCalledCard().millis)

        val timeline = EstimateTimeline(PartnerEstimator(fast)).updateTimed(record.play(card("2D")).game)
        val merged = record.play(card("2D")).withFirstTimes(timeline)
        assertEquals(listOf(1.0, 2.0, 3.0, 4.0, timeline.last().millis), merged.map { it.millis })
        assertEquals(timeline.map { it.estimate }, merged.map { it.estimate })
    }
}
