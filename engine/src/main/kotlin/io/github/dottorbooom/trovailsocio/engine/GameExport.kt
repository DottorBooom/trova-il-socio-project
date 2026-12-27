package io.github.dottorbooom.trovailsocio.engine

/** How it is known who had the called card. */
public enum class OutcomeSource { CALLED_CARD_PLAYED, DECLARED_AT_END, UNKNOWN }

/**
 * A game as it is exported, with everything needed to repeat its estimates. See docs/game-format.md.
 *
 * The game in [record] is always canonical: no names, and seats counted from whoever led the first
 * trick. [steps] has an entry for each moment, from before the first card on. [holder] is who had the
 * called card, if known.
 */
public data class GameExport(
    val appVersion: String,
    val engineCommit: String,
    val config: EstimatorConfig,
    val seed: Long,
    val record: GameRecord,
    val steps: List<TimedEstimate>,
    val holder: Int?,
    val source: OutcomeSource,
    val endedAtEpochSec: Long? = null,
    /** See [ENGINE_MATH]. */
    val engineMath: String = ENGINE_MATH,
) {
    val game: Game get() = record.game

    /** The same game after the user says who had the called card, or that they do not know. */
    public fun declareHolder(holder: Int?): GameExport {
        require(source != OutcomeSource.CALLED_CARD_PLAYED) { "The called card was played: there is nothing to declare" }
        return copy(holder = holder, source = if (holder == null) OutcomeSource.UNKNOWN else OutcomeSource.DECLARED_AT_END)
    }

    init {
        val setup = game.setup
        require(setup.players == CANONICAL_NAMES && setup.opener == 0 && game == game.canonical()) { "The seats are not canonical" }
        require(steps.size == game.plays.size + 1) { "There are ${steps.size} estimates for ${game.plays.size} plays" }
        for (step in steps) {
            val probabilities = step.estimate.holderProbabilities
            require(step.estimate.caller == setup.caller && probabilities.size == PLAYER_COUNT) { "An estimate is about other players" }
            require(probabilities.all { it in 0.0..1.0 }) { "A probability is out of range" }
        }
        require((holder == null) == (source == OutcomeSource.UNKNOWN)) { "The outcome does not match its source" }
        require(holder == null || holder in game.partnerKnowledge.possibleHolders) { "The outcome contradicts the plays" }
        require((source == OutcomeSource.CALLED_CARD_PLAYED) == game.isCalledCardOut) { "The outcome contradicts the plays" }
    }

    public companion object {
        /**
         * Prepares a game for export. The [record] and its [timeline] are about the real seats, and so
         * is [declaredHolder]: who had the called card according to the user, if it was never played.
         * It is not needed if the user's own hand has it.
         */
        public fun of(
            record: GameRecord,
            timeline: List<TimedEstimate>,
            config: EstimatorConfig,
            seed: Long,
            appVersion: String,
            engineCommit: String,
            declaredHolder: Int? = null,
            endedAtEpochSec: Long? = null,
        ): GameExport {
            val game = record.game
            val shift = -game.openingSeat
            val holder = game.partnerKnowledge.holder ?: declaredHolder
            return GameExport(
                appVersion = appVersion,
                engineCommit = engineCommit,
                config = config,
                seed = seed,
                record = record.copy(game = game.canonical(), millis = emptyList()),
                steps = record.withFirstTimes(timeline).map { it.copy(estimate = it.estimate.rotated(shift)) },
                holder = holder?.rotated(shift),
                source = when {
                    game.isCalledCardOut -> OutcomeSource.CALLED_CARD_PLAYED
                    holder != null -> OutcomeSource.DECLARED_AT_END
                    else -> OutcomeSource.UNKNOWN
                },
                endedAtEpochSec = endedAtEpochSec,
            )
        }
    }
}

private val Game.isCalledCardOut: Boolean get() = plays.any { it.card == calledCard }

/** Turns exported games into JSON and back, without losing a bit of any number. */
public object GameExportCodec {
    public const val SCHEMA_VERSION: Int = 1

    public fun encode(export: GameExport): String {
        val record = export.record
        val game = record.game
        val setup = game.setup
        val holder = export.holder
        return writeJson(
            linkedMapOf(
                "schemaVersion" to SCHEMA_VERSION,
                "gameId" to record.id,
                "startedAtEpochSec" to record.startedAtEpochSec,
                "endedAtEpochSec" to export.endedAtEpochSec,
                "appVersion" to export.appVersion,
                "engineCommit" to export.engineCommit,
                "engineMath" to export.engineMath,
                "engineConfig" to export.config.settings(),
                "seed" to export.seed,
                "canonicalSeats" to record.canonicalSeats,
                "hasCorrections" to record.hasCorrections,
                "isTest" to record.isTest,
                "players" to setup.players,
                "rules" to linkedMapOf(
                    "direction" to setup.rules.direction.jsonName,
                    "raiseOnlyOnTwo" to setup.rules.raiseOnlyOnTwo,
                    "blindFirstTrick" to setup.rules.blindFirstTrick.jsonName,
                    "blindMinTarget" to setup.rules.blindMinTarget,
                    "trumpCountsInBlindTrick" to setup.rules.trumpCountsInBlindTrick,
                ),
                "callerSeat" to setup.caller,
                "target" to setup.target,
                "calledRank" to setup.calledRank.code.toString(),
                "calledCard" to game.calledCard?.code,
                "blindTrick" to setup.isFirstTrickBlind,
                "userSeat" to setup.me,
                "userHand" to setup.myHand?.sortedBy { it.index }?.map { it.code },
                "userExcludesCalledCard" to setup.iDontHaveCalledCard,
                "userTookBackExclusion" to record.tookBackExclusion,
                "steps" to export.steps.mapIndexed { index, step -> encodeStep(index, game.plays.getOrNull(index - 1), step) },
                "outcome" to linkedMapOf(
                    "isComplete" to (game.phase == GamePhase.FINISHED),
                    "isSolo" to holder?.let { it == setup.caller },
                    "partnerSeat" to holder?.takeIf { it != setup.caller },
                    "source" to export.source.jsonName,
                ),
            ),
        ) + "\n"
    }

    private fun encodeStep(index: Int, play: Play?, step: TimedEstimate): Map<String, Any?> {
        val estimate = step.estimate
        val fields = linkedMapOf<String, Any?>("step" to index)
        if (play != null) {
            fields["trick"] = trickOf(index)
            fields["seat"] = play.player
            fields["card"] = play.card.code
        }
        fields["probabilities"] = estimate.holderProbabilities
        fields["shown"] = estimate.holderProbabilities.map(::percent)
        fields["samples"] = estimate.samples
        fields["effectiveSamples"] = estimate.effectiveSamples
        fields["durationMs"] = step.millis
        return fields
    }

    private fun trickOf(step: Int) = (step - 1) / PLAYER_COUNT + 1

    /** Throws an [IllegalArgumentException] saying what is wrong if [text] is not a valid exported game. */
    public fun decode(text: String): GameExport {
        val root = Fields(readJson(text), "the game")
        val version = root.int("schemaVersion")
        require(version == SCHEMA_VERSION) { "Unsupported schemaVersion: $version" }
        val isBlind = root.boolean("blindTrick")
        val calledCard = root.textOrNull("calledCard")?.let(::card)
        val rules = root.fields("rules")
        val setup = GameSetup(
            players = root.list("players").map { it as? String ?: throw JsonException("Wrong value in players") },
            caller = root.int("callerSeat"),
            calledRank = rank(root.text("calledRank")),
            calledSuit = calledCard?.suit.takeUnless { isBlind },
            opener = 0,
            target = root.int("target"),
            me = root.intOrNull("userSeat"),
            myHand = root.listOrNull("userHand")?.let { hand ->
                hand.map { card(it as? String ?: throw JsonException("Wrong value in userHand")) }.toSet()
                    .also { require(it.size == hand.size) { "A card is repeated in userHand" } }
            },
            rules = GameRules(
                direction = enum(rules.text("direction")),
                blindFirstTrick = enum(rules.text("blindFirstTrick")),
                blindMinTarget = rules.int("blindMinTarget"),
                trumpCountsInBlindTrick = rules.boolean("trumpCountsInBlindTrick"),
                raiseOnlyOnTwo = rules.boolean("raiseOnlyOnTwo"),
            ),
            iDontHaveCalledCard = root.boolean("userExcludesCalledCard"),
        )
        require(setup.isFirstTrickBlind == isBlind) { "blindTrick does not follow from the rules" }
        require(calledCard == null || calledCard.rank == setup.calledRank) { "calledCard and calledRank do not match" }

        val steps = root.list("steps").mapIndexed { index, step -> Fields(step, "step $index").also { check(index, it) } }
        val events = steps.drop(1).map<Fields, GameEvent> { GameEvent.CardPlayed(card(it.text("card")), it.int("seat")) }.toMutableList()
        if (isBlind && calledCard != null) {
            require(events.size >= PLAYER_COUNT) { "The suit is declared before the end of the blind trick" }
            events.add(PLAYER_COUNT, GameEvent.SuitDeclared(calledCard.suit))
        }
        val game = Game.restore(setup, events)
        val outcome = root.fields("outcome")
        require(outcome.boolean("isComplete") == (game.phase == GamePhase.FINISHED)) { "isComplete contradicts the plays" }
        return GameExport(
            appVersion = root.text("appVersion"),
            engineCommit = root.text("engineCommit"),
            config = EstimatorConfig.of(root.fields("engineConfig").numbers()),
            seed = root.long("seed"),
            record = GameRecord(
                game = game,
                canonicalSeats = root.boolean("canonicalSeats"),
                hasCorrections = root.boolean("hasCorrections"),
                tookBackExclusion = root.boolean("userTookBackExclusion"),
                isTest = root.boolean("isTest"),
                id = root.textOrNull("gameId"),
                startedAtEpochSec = root.longOrNull("startedAtEpochSec"),
            ),
            steps = steps.map { decodeEstimate(it, setup.caller) },
            holder = holder(outcome, setup.caller),
            source = enum(outcome.text("source")),
            endedAtEpochSec = root.longOrNull("endedAtEpochSec"),
            engineMath = root.text("engineMath"),
        )
    }

    private fun check(index: Int, step: Fields) {
        require(step.int("step") == index) { "The steps are not in order" }
        if (index > 0) require(step.int("trick") == trickOf(index)) { "Step $index is in the wrong trick" }
    }

    private fun decodeEstimate(step: Fields, caller: Int): TimedEstimate {
        val probabilities = step.list("probabilities").map { (it as? JsonNumber ?: throw JsonException("Wrong value in probabilities")).text.toDouble() }
        require(step.list("shown") == probabilities.map(::percent)) { "The percentages shown do not match the probabilities" }
        return TimedEstimate(
            PartnerEstimate(caller, probabilities, step.doubleOrNull("effectiveSamples"), step.intOrNull("samples")),
            step.double("durationMs"),
        )
    }

    private fun holder(outcome: Fields, caller: Int): Int? {
        val partner = outcome.intOrNull("partnerSeat")
        return when (outcome.booleanOrNull("isSolo")) {
            true -> caller.also { require(partner == null) { "A caller alone has no partner" } }
            false -> requireNotNull(partner) { "partnerSeat is missing" }.also { require(it != caller) { "The caller is not a partner" } }
            null -> null.also { require(partner == null) { "isSolo is missing" } }
        }
    }

    private const val RANK_CODES = "24567FCR3A"
    private const val SUIT_CODES = "DCSB"

    private val Rank.code: Char get() = RANK_CODES[ordinal]
    private val Card.code: String get() = "${rank.code}${SUIT_CODES[suit.ordinal]}"

    private fun rank(code: String): Rank =
        requireNotNull(Rank.entries.getOrNull(if (code.length == 1) RANK_CODES.indexOf(code) else -1)) { "No such rank: $code" }

    private fun card(code: String): Card = requireNotNull(Card.DECK.find { it.code == code }) { "No such card: $code" }

    private val Enum<*>.jsonName: String get() = name.lowercase()

    private inline fun <reified T : Enum<T>> enum(name: String): T =
        requireNotNull(enumValues<T>().find { it.jsonName == name }) { "Unknown value: $name" }
}

/** The members of a JSON object, with an error that names the one that is missing or wrong. */
private class Fields(json: Any?, private val owner: String) {
    private val members = json as? Map<*, *> ?: throw JsonException("$owner is not an object")

    private inline fun <reified T : Any> optional(key: String): T? {
        if (key !in members) throw JsonException("$key is missing in $owner")
        val value = members[key] ?: return null
        return value as? T ?: throw JsonException("$key is wrong in $owner")
    }

    private fun <T : Any> required(key: String, value: T?): T = value ?: throw JsonException("$key is null in $owner")

    private fun <T : Any> number(key: String, convert: (String) -> T?): T? =
        optional<JsonNumber>(key)?.let { convert(it.text) ?: throw JsonException("$key is wrong in $owner") }

    fun textOrNull(key: String): String? = optional(key)
    fun text(key: String): String = required(key, textOrNull(key))
    fun booleanOrNull(key: String): Boolean? = optional(key)
    fun boolean(key: String): Boolean = required(key, booleanOrNull(key))
    fun listOrNull(key: String): List<*>? = optional(key)
    fun list(key: String): List<*> = required(key, listOrNull(key))
    fun intOrNull(key: String): Int? = number(key, String::toIntOrNull)
    fun int(key: String): Int = required(key, intOrNull(key))
    fun longOrNull(key: String): Long? = number(key, String::toLongOrNull)
    fun long(key: String): Long = required(key, longOrNull(key))
    fun doubleOrNull(key: String): Double? = number(key, String::toDoubleOrNull)
    fun double(key: String): Double = required(key, doubleOrNull(key))
    fun fields(key: String): Fields = Fields(optional<Map<*, *>>(key), key)

    fun numbers(): Map<String, String> = members.entries.associate { (key, value) ->
        key as String to (value as? JsonNumber ?: throw JsonException("$key is wrong in $owner")).text
    }
}
