package io.github.dottorbooom.trovailsocio.engine

import java.util.SplittableRandom
import java.util.stream.IntStream
import kotlin.math.exp
import kotlin.math.ln

/**
 * Who may have the called card. [holderProbabilities] has one entry per seat and adds up to 1; the
 * caller's entry is the probability that the caller plays alone. [effectiveSamples] says how many
 * sampled deals really counted for the weakest hypothesis, and [samples] how many were dealt for the
 * hypothesis that needed the most; both are null if nothing was sampled.
 */
public data class PartnerEstimate(
    val caller: Int,
    val holderProbabilities: List<Double>,
    val effectiveSamples: Double?,
    val samples: Int? = null,
) {
    public val callerAloneProbability: Double get() = holderProbabilities[caller]

    /** The most likely partner; the caller is not one. */
    public val mostLikelyPartner: Int
        get() = holderProbabilities.indices.filter { it != caller }.maxBy { holderProbabilities[it] }
}

/**
 * Estimates who the secret partner is from the cards played, by weighted Monte Carlo.
 *
 * For every possible holder of the called card it samples deals consistent with what is known, and
 * weighs each one by how plausible the plays seen so far would have been with those hands. Callers
 * are dealt more cards of the suit they called than chance would give them.
 *
 * Other players do not know the user's hand. Their choices are therefore judged against a second,
 * public estimate that ignores it, computed at each earlier play and cached here. An instance can
 * be reused for the whole game, undo and corrections included. Results depend only on the game,
 * the configuration and the [seed].
 */
public class PartnerEstimator(
    private val config: EstimatorConfig = EstimatorConfig.DEFAULT,
    private val seed: Long = 0,
) {
    private class Step(val play: Play, val context: PlayContext?, val belief: PartnerEstimate?)

    private var cachedFor: Pair<GameSetup, Suit>? = null
    private val steps = mutableListOf<Step>()

    @Synchronized
    public fun estimate(game: Game): PartnerEstimate {
        val setup = game.setup
        val knowledge = game.partnerKnowledge
        knowledge.holder?.let { holder ->
            return PartnerEstimate(setup.caller, List(PLAYER_COUNT) { if (it == holder) 1.0 else 0.0 }, null)
        }
        val trump = game.trump ?: return estimateBeforeDeclaration(game)
        val policy = PlayPolicy(config.policy, trump, checkNotNull(game.calledCard).index, setup.caller)
        updateSteps(game, trump, policy)
        val known = Knowledge(setup, checkNotNull(game.calledCard), steps, setup.myHand)
        return known.estimate(policy, config.shownSamples)
    }

    /** The public estimate each play was judged against in the last [estimate]; null in a blind trick. */
    @Synchronized
    internal fun publicBeliefs(): List<List<Double>?> = steps.map { it.belief?.holderProbabilities }

    /** Extends the cached public steps to cover all the plays of [game], dropping those undone. */
    private fun updateSteps(game: Game, trump: Suit, policy: PlayPolicy) {
        val plays = game.plays
        val publicSetup = game.setup.copy(me = null, myHand = null, iDontHaveCalledCard = false)
        if (cachedFor != publicSetup to trump) steps.clear()
        cachedFor = publicSetup to trump
        val reusable = steps.zip(plays).takeWhile { (step, play) -> step.play == play }.size
        steps.subList(reusable, steps.size).clear()

        for (index in reusable until plays.size) {
            val play = plays[index]
            val trickIndex = index / PLAYER_COUNT
            // Nobody knows the trump, nor who the partner is, during a blind trick: it says nothing.
            val isBlind = trickIndex == 0 && game.setup.isFirstTrickBlind
            val belief = if (isBlind) null else {
                Knowledge(publicSetup, Card(publicSetup.calledRank, trump), steps, myHand = null)
                    .estimate(policy, config.publicSamples)
            }
            val context = belief?.let {
                policy.context(
                    player = play.player,
                    trick = plays.subList(trickIndex * PLAYER_COUNT, index),
                    trickIndex = trickIndex,
                    played = steps.fold(0L) { mask, step -> mask or bit(step.play.card.index) },
                    belief = it.holderProbabilities.toDoubleArray(),
                )
            }
            steps += Step(play, context, belief)
        }
    }

    /**
     * During and right after a blind trick any card of the called rank may be the one. Plays say
     * nothing yet, so this only counts the deals consistent with the cards seen.
     */
    private fun estimateBeforeDeclaration(game: Game): PartnerEstimate {
        val setup = game.setup
        val prior = prior(setup)
        val slots = freeSlots(setup, game.plays, setup.myHand != null)
        val weights = DoubleArray(PLAYER_COUNT)
        for (suit in Suit.entries) {
            val card = Card(setup.calledRank, suit)
            val seenAt = game.plays.find { it.card == card }?.player
                ?: setup.me.takeIf { setup.myHand.orEmpty().contains(card) }
            if (setup.iDontHaveCalledCard && seenAt == setup.me) continue
            for (seat in 0 until PLAYER_COUNT) {
                val share = when (seenAt) {
                    null -> slots[seat].toDouble() / slots.sum()
                    seat -> 1.0
                    else -> 0.0
                }
                weights[seat] += share * if (seat == seenAt) basePrior(setup, seat) else prior[seat]
            }
        }
        return PartnerEstimate(setup.caller, weights.map { it / weights.sum() }, null)
    }

    private fun basePrior(setup: GameSetup, seat: Int) =
        if (seat == setup.caller) config.callerAlonePrior else (1 - config.callerAlonePrior) / (PLAYER_COUNT - 1)

    /** The initial probabilities, equal for all the candidates but the caller. */
    private fun prior(setup: GameSetup): DoubleArray {
        val excludesMe = setup.myHand != null || setup.iDontHaveCalledCard
        val candidates = (0 until PLAYER_COUNT).filter { it != setup.caller && !(excludesMe && it == setup.me) }
        return DoubleArray(PLAYER_COUNT) { seat ->
            when {
                excludesMe && seat == setup.me -> 0.0
                seat == setup.caller -> config.callerAlonePrior
                else -> (1 - config.callerAlonePrior) / candidates.size
            }
        }
    }

    /** How many unknown cards each player still has. */
    private fun freeSlots(setup: GameSetup, plays: List<Play>, isMyHandKnown: Boolean) = IntArray(PLAYER_COUNT) { seat ->
        if (isMyHandKnown && seat == setup.me) 0 else HAND_SIZE - plays.count { it.player == seat }
    }

    /** What an observer knows after some plays; [myHand] is null for the public point of view. */
    private inner class Knowledge(setup: GameSetup, calledCard: Card, private val steps: List<Step>, myHand: Set<Card>?) {
        private val caller = setup.caller
        private val called = bit(calledCard.index)
        private val knownSeat = if (myHand == null) -1 else checkNotNull(setup.me)
        private val slots = freeSlots(setup, steps.map { it.play }, myHand != null)
        private val prior = prior(setup)
        private val trumps = Card.DECK.filter { it.suit == calledCard.suit }.fold(0L) { mask, card -> mask or bit(card.index) }
        private val knownCards = LongArray(PLAYER_COUNT)

        /** What was known before the first play that counts: my hand and the blind trick, if any. */
        private val knownAtStart: LongArray

        /** Trumps first. */
        private val hiddenCards: IntArray
        private val hiddenTrumps: Int

        init {
            fun show(seat: Int, card: Card) {
                knownCards[seat] = knownCards[seat] or bit(card.index)
            }
            myHand?.forEach { show(knownSeat, it) }
            val (blind, open) = steps.partition { it.context == null }
            blind.forEach { show(it.play.player, it.play.card) }
            knownAtStart = knownCards.copyOf()
            open.forEach { show(it.play.player, it.play.card) }
            val known = knownCards.fold(called) { all, cards -> all or cards }
            val (hiddenTrump, hiddenPlain) = Card.DECK.map { it.index }.filter { known and bit(it) == 0L }
                .partition { trumps and bit(it) != 0L }
            hiddenCards = (hiddenTrump + hiddenPlain).toIntArray()
            hiddenTrumps = hiddenTrump.size
        }

        /**
         * How likely it is that the caller has 0, 1, 2... more trumps among the cards not [seen] yet,
         * if [holder] has the called card. The sum, not 1, compares this with other moments of the game.
         */
        private fun trumpWeights(holder: Int, seen: LongArray): DoubleArray {
            val known = seen.fold(called) { all, cards -> all or cards }
            val leftTrumps = (trumps and known.inv()).countOneBits()
            val left = DECK_SIZE - known.countOneBits()
            val hand = if (holder == caller) seen[caller] or called else seen[caller]
            val missing = HAND_SIZE - hand.countOneBits()
            return DoubleArray(missing + 1) { count ->
                val chance = combinations(leftTrumps, count) * combinations(left - leftTrumps, missing - count) / combinations(left, missing)
                chance * exp(config.callerSuitTilt * ((hand and trumps).countOneBits() + count))
            }
        }

        /** The initial weight of a hypothesis, given only which cards were seen and where. */
        private fun logPrior(holder: Int): Double {
            // A holder with more unknown cards is compatible with proportionally more deals.
            val fit = trumpWeights(holder, knownCards).sum() / trumpWeights(holder, knownAtStart).sum()
            return ln(prior[holder] * slots[holder] * fit)
        }

        fun estimate(policy: PlayPolicy, samples: Int): PartnerEstimate {
            val hypotheses = (0 until PLAYER_COUNT).filter { prior[it] * slots[it] > 0 }
            val informative = steps.filter { it.context != null && it.play.player != knownSeat }
            if (informative.isEmpty()) {
                return normalize(hypotheses.associateWith(::logPrior), null)
            }
            val weights = hypotheses.associateWithTo(LinkedHashMap()) { DoubleArray(0) }
            var pending = hypotheses
            var target = samples
            while (pending.isNotEmpty()) {
                addSamples(policy, informative, weights, pending, target)
                target *= 2
                pending = pending.filter { effectiveSamples(weights.getValue(it)) < config.minEffectiveSamples }
                if (target > samples * config.maxSampleFactor) break
            }
            return normalize(
                weights.mapValues { (holder, logs) -> logPrior(holder) + logMean(logs) },
                weights.values.minOf(::effectiveSamples),
                weights.values.maxOf { it.size },
            )
        }

        private fun normalize(logs: Map<Int, Double>, effectiveSamples: Double?, samples: Int? = null): PartnerEstimate {
            val highest = logs.values.max()
            val relative = List(PLAYER_COUNT) { seat -> logs[seat]?.let { exp(it - highest) } ?: 0.0 }
            return PartnerEstimate(caller, relative.map { it / relative.sum() }, effectiveSamples, samples)
        }

        /** Brings the log weights of every hypothesis in [pending] up to [target] samples. */
        private fun addSamples(
            policy: PlayPolicy,
            informative: List<Step>,
            weights: MutableMap<Int, DoubleArray>,
            pending: List<Int>,
            target: Int,
        ) {
            // Fixed-size chunks, each with its own seed, keep results independent of the threads used.
            val chunks = pending.flatMap { holder ->
                (weights.getValue(holder).size until target step CHUNK_SIZE).map { start -> holder to start }
            }
            val results = arrayOfNulls<DoubleArray>(chunks.size)
            IntStream.range(0, chunks.size).parallel().forEach { index ->
                val (holder, start) = chunks[index]
                val chunkSeed = listOf(seed, steps.size, holder, start, knownSeat).hashCode().toLong()
                val size = minOf(CHUNK_SIZE, target - start)
                results[index] = sample(policy, informative, holder, size, SplittableRandom(chunkSeed))
            }
            for (holder in pending) {
                weights[holder] = chunks.indices.filter { chunks[it].first == holder }
                    .fold(weights.getValue(holder)) { all, index -> all + checkNotNull(results[index]) }
            }
        }

        private fun sample(
            policy: PlayPolicy,
            informative: List<Step>,
            holder: Int,
            count: Int,
            random: SplittableRandom,
        ): DoubleArray {
            val deck = hiddenCards.copyOf()
            val hands = LongArray(PLAYER_COUNT)
            val trumpWeights = trumpWeights(holder, knownCards)
            val covertShare = config.policy.covertProbability
            return DoubleArray(count) {
                deal(holder, trumpWeights, deck, hands, random)
                var log = 0.0
                // Both partner styles are weighed on every deal, instead of drawing one at random.
                var openLog = 0.0
                var covertLog = 0.0
                for (step in informative) {
                    val context = checkNotNull(step.context)
                    val seat = step.play.player
                    val hand = hands[seat] and context.played.inv()
                    val card = step.play.card.index
                    fun logProbability(role: Role) = ln(policy.probability(context, hand, role.ordinal, card))
                    when {
                        seat == caller ->
                            log += logProbability(if (holder == caller) Role.LONE_CALLER else Role.CALLER)
                        seat == holder -> {
                            openLog += logProbability(Role.OPEN_PARTNER)
                            covertLog += logProbability(Role.COVERT_PARTNER)
                        }
                        else -> log += logProbability(Role.DEFENDER)
                    }
                }
                log + ln((1 - covertShare) * exp(openLog) + covertShare * exp(covertLog))
            }
        }

        /** Fills [hands] with a random deal in which [holder] has the called card. */
        private fun deal(holder: Int, trumpWeights: DoubleArray, deck: IntArray, hands: LongArray, random: SplittableRandom) {
            hiddenCards.copyInto(deck)
            // The caller comes first: how many trumps, then which ones, then the other cards.
            val trumpCount = pick(trumpWeights, random)
            val plainCount = trumpWeights.lastIndex - trumpCount
            hands[caller] = knownCards[caller] or draw(deck, 0, hiddenTrumps, trumpCount, random) or
                draw(deck, hiddenTrumps, deck.size, plainCount, random)
            // The cards given out stay at the start of the deck.
            repeat(plainCount) { swap(deck, trumpCount + it, hiddenTrumps + it) }
            var next = trumpWeights.lastIndex
            for (seat in 0 until PLAYER_COUNT) {
                if (seat == caller) continue
                val missing = if (seat == holder) slots[seat] - 1 else slots[seat]
                hands[seat] = knownCards[seat] or draw(deck, next, deck.size, missing, random)
                next += missing
            }
            hands[holder] = hands[holder] or called
        }
    }

    private companion object {
        const val CHUNK_SIZE = 250

        fun swap(deck: IntArray, a: Int, b: Int) {
            val card = deck[a]
            deck[a] = deck[b]
            deck[b] = card
        }

        /** Brings [count] random cards of the given part of the [deck] to its start, and returns them as a mask. */
        fun draw(deck: IntArray, from: Int, until: Int, count: Int, random: SplittableRandom): Long {
            var cards = 0L
            for (position in from until from + count) {
                swap(deck, position, random.nextInt(position, until))
                cards = cards or bit(deck[position])
            }
            return cards
        }

        /** A random index, each with a chance proportional to its weight. */
        fun pick(weights: DoubleArray, random: SplittableRandom): Int {
            var left = random.nextDouble() * weights.sum()
            for (index in weights.indices) {
                left -= weights[index]
                if (left < 0) return index
            }
            return weights.indexOfLast { it > 0 }
        }

        fun combinations(total: Int, chosen: Int): Double {
            if (chosen > total) return 0.0
            return (1..chosen).fold(1.0) { product, i -> product * (total - chosen + i) / i }
        }

        fun logMean(logs: DoubleArray): Double {
            val highest = logs.max()
            return highest + ln(logs.sumOf { exp(it - highest) } / logs.size)
        }

        fun effectiveSamples(logs: DoubleArray): Double {
            val highest = logs.max()
            val sum = logs.sumOf { exp(it - highest) }
            return sum * sum / logs.sumOf { exp(2 * (it - highest)) }
        }
    }
}
