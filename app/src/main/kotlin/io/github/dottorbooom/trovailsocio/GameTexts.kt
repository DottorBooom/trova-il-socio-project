package io.github.dottorbooom.trovailsocio

import io.github.dottorbooom.trovailsocio.engine.BlindFirstTrick
import io.github.dottorbooom.trovailsocio.engine.Card
import io.github.dottorbooom.trovailsocio.engine.Game
import io.github.dottorbooom.trovailsocio.engine.GamePhase
import io.github.dottorbooom.trovailsocio.engine.IllegalMove
import io.github.dottorbooom.trovailsocio.engine.OutcomeSource
import io.github.dottorbooom.trovailsocio.engine.PlayDirection
import io.github.dottorbooom.trovailsocio.engine.PlayEffect
import io.github.dottorbooom.trovailsocio.engine.Rank
import io.github.dottorbooom.trovailsocio.engine.Shift
import io.github.dottorbooom.trovailsocio.engine.ShiftKind
import io.github.dottorbooom.trovailsocio.engine.Suit
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** The order in which cards are shown, left to right: by face value, not by strength. */
val RANKS_AS_SHOWN: List<Rank> = listOf(
    Rank.KING,
    Rank.KNIGHT,
    Rank.JACK,
    Rank.SEVEN,
    Rank.SIX,
    Rank.FIVE,
    Rank.FOUR,
    Rank.THREE,
    Rank.TWO,
    Rank.ACE,
)

fun Texts.suit(suit: Suit): String = this(
    when (suit) {
        Suit.DENARI -> R.string.suit_coins
        Suit.COPPE -> R.string.suit_cups
        Suit.SPADE -> R.string.suit_swords
        Suit.BASTONI -> R.string.suit_clubs
    },
)

fun Texts.rank(rank: Rank): String = when (rank) {
    Rank.ACE -> this(R.string.rank_ace)
    Rank.KING -> this(R.string.rank_king)
    Rank.KNIGHT -> this(R.string.rank_knight)
    Rank.JACK -> this(R.string.rank_jack)
    else -> rank.digit
}

/** The mark in the corner of the card. */
fun Texts.mark(rank: Rank): String = when (rank) {
    Rank.ACE -> this(R.string.mark_ace)
    Rank.KING -> this(R.string.mark_king)
    Rank.KNIGHT -> this(R.string.mark_knight)
    Rank.JACK -> this(R.string.mark_jack)
    else -> rank.digit
}

private val Rank.digit: String
    get() = when (this) {
        Rank.SEVEN -> "7"
        Rank.SIX -> "6"
        Rank.FIVE -> "5"
        Rank.FOUR -> "4"
        Rank.THREE -> "3"
        Rank.TWO -> "2"
        Rank.ACE, Rank.KING, Rank.KNIGHT, Rank.JACK -> error("$this has a name")
    }

fun Texts.card(card: Card): String = this(R.string.card, rank(card.rank), suit(card.suit))

fun Texts.theCard(card: Card): String = this(if (card.rank == Rank.ACE) R.string.the_ace else R.string.the_card, card(card))

fun Texts.points(points: Int): String = plural(R.plurals.points, points)

/** What a seat without a name is called wherever names are kept: in the game in progress and in the archive. */
fun defaultPlayerName(seat: Int): String = "Giocatore ${seat + 1}"

private val DEFAULT_PLAYER_NAME = Regex("Giocatore ([1-5])")

/** The name to show: the one the user entered, as it is, or the default one in the language in use. */
fun Texts.player(name: String): String =
    DEFAULT_PLAYER_NAME.matchEntire(name)?.let { this(R.string.player_default, it.groupValues[1].toInt()) } ?: name

fun Texts.players(names: List<String>): List<String> = names.map(::player)

fun Texts.direction(direction: PlayDirection): String = this(
    when (direction) {
        PlayDirection.CLOCKWISE -> R.string.clockwise
        PlayDirection.COUNTERCLOCKWISE -> R.string.counterclockwise
    },
)

fun Texts.blindFirstTrick(rule: BlindFirstTrick): String = this(
    when (rule) {
        BlindFirstTrick.NEVER -> R.string.blind_never
        BlindFirstTrick.HIGH_BID_ON_TWO -> R.string.blind_on_two
        BlindFirstTrick.ALWAYS -> R.string.blind_always
    },
)

fun Texts.refusal(move: IllegalMove): String = this(
    when (move) {
        IllegalMove.CARD_ALREADY_PLAYED -> R.string.move_already_played
        IllegalMove.PLAYER_ALREADY_IN_TRICK -> R.string.move_player_already_in_trick
        IllegalMove.CARD_NOT_IN_MY_HAND -> R.string.move_not_in_my_hand
        IllegalMove.CARD_IS_IN_MY_HAND -> R.string.move_in_my_hand
        IllegalMove.SUIT_NOT_DECLARED -> R.string.move_suit_not_declared
        IllegalMove.SUIT_DECLARATION_NOT_EXPECTED -> R.string.move_declaration_not_expected
        IllegalMove.GAME_FINISHED -> R.string.move_game_finished
        IllegalMove.NO_SUCH_PLAY, IllegalMove.NO_SUCH_PLAYER -> R.string.move_invalid_correction
        IllegalMove.CALLED_CARD_RULED_OUT -> R.string.move_called_card_ruled_out
    },
)

/** What saying "I don't have the called card" does. The same before the game and after a blind trick. */
fun Texts.exclusionNote(isCaller: Boolean): String = this(if (isCaller) R.string.lack_note_caller else R.string.lack_note)

/** A player as a possible holder of the called card: for the caller, that means playing alone. */
fun Texts.holder(players: List<String>, caller: Int, seat: Int): String =
    player(players[seat]).let { if (seat == caller) this(R.string.player_alone, it) else it }

/** Who called what, and for how many points. */
fun Texts.call(game: Game, players: List<String> = game.setup.players): String {
    val setup = game.setup
    val caller = player(players[setup.caller])
    val card = game.calledCard ?: return this(R.string.call_summary_blind, caller, rank(setup.calledRank), setup.target)
    return this(R.string.call_summary, caller, card(card), setup.target)
}

fun Texts.call(game: ArchivedGame): String = call(game.export.game, game.names)

/** Who had the called card in an archived game, and how it is known. */
fun Texts.outcome(game: ArchivedGame): String {
    val holder = game.export.holder ?: return this(R.string.outcome_unknown)
    val isAlone = holder == game.export.game.setup.caller
    val who = this(if (isAlone) R.string.outcome_alone else R.string.outcome_partner, player(game.names[holder]))
    return if (game.export.source == OutcomeSource.DECLARED_AT_END) this(R.string.outcome_told, who) else who
}

fun Texts.date(game: ArchivedGame, zone: ZoneId = ZoneId.systemDefault()): String {
    val seconds = game.export.record.startedAtEpochSec ?: game.export.endedAtEpochSec ?: return this(R.string.date_unknown)
    return DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", language.locale).withZone(zone).format(Instant.ofEpochSecond(seconds))
}

/** What to know before using the game to judge the estimates. */
fun Texts.notes(game: ArchivedGame): List<String> = listOfNotNull(
    R.string.note_interrupted.takeIf { game.export.game.phase != GamePhase.FINISHED },
    R.string.note_corrected.takeIf { game.export.record.hasCorrections },
    R.string.note_trial.takeIf { game.export.record.isTest },
).map { this(it) }

/** One sentence about a play that moved the probability of [seat]. */
fun Texts.explain(shift: Shift, players: List<String>, caller: Int, seat: Int): String {
    val names = players(players)
    val who = names[shift.play.player]
    val declared = shift.declaredSuit
    val sentence = when {
        declared != null -> this(R.string.play_declared, names[caller], suit(declared))
        // Without a trump, nobody could tell whose trick it was.
        shift.isBlind -> this(R.string.play_blind, who, card(shift.play.card))
        else -> action(shift, who, names[caller].takeIf { shift.play.player != caller })
            .let { if (shift.isLastToPlay) this(R.string.play_last, it) else it }
    }
    return this(R.string.change, sentence, change(shift, names, seat))
}

/** What [who] did to the trick. The [caller] is null when it is them. */
private fun Texts.action(shift: Shift, who: String, caller: String?): String {
    val points = shift.play.card.points
    val isLoad = shift.play.card.rank.isLoad
    val card = card(shift.play.card)
    if (caller == null) {
        return when (shift.effect) {
            PlayEffect.LEADS -> this(R.string.play_leads, who, card)
            PlayEffect.TAKES_FROM_CALLER, PlayEffect.TAKES_FROM_OTHER -> this(R.string.play_beats_other_by_caller, who, card)
            PlayEffect.LEAVES_TO_CALLER, PlayEffect.LEAVES_TO_OTHER -> when {
                isLoad -> this(R.string.play_load_to_other_by_caller, who, card)
                points > 0 -> this(R.string.play_points_to_other_by_caller, who, card, points(points))
                else -> this(R.string.play_nothing_to_other_by_caller, who, card)
            }
        }
    }
    return when (shift.effect) {
        PlayEffect.LEADS -> this(R.string.play_leads, who, card)
        PlayEffect.TAKES_FROM_CALLER -> this(R.string.play_beats_caller, who, card, caller)
        PlayEffect.TAKES_FROM_OTHER -> this(R.string.play_beats_other, who, card, caller)
        PlayEffect.LEAVES_TO_CALLER -> when {
            isLoad -> this(R.string.play_load_to_caller, who, card, caller)
            points > 0 -> this(R.string.play_points_to_caller, who, card, caller, points(points))
            else -> this(R.string.play_nothing_to_caller, who, card, caller)
        }
        PlayEffect.LEAVES_TO_OTHER -> when {
            isLoad -> this(R.string.play_load_to_other, who, card, caller)
            points > 0 -> this(R.string.play_points_to_other, who, card, caller, points(points))
            else -> this(R.string.play_nothing_to_other, who, card, caller)
        }
    }
}

/**
 * The change for [seat], split into its causes when both matter, for example
 * "−5.0% (−2.8% for having one card fewer, −2.2% for the card played)". The [names] are those to show.
 */
fun Texts.change(shift: Shift, names: List<String>, seat: Int): String {
    val total = signedPercent(shift.delta)
    val bySlots = signedPercent(shift.slotDelta)
    val byInfo = signedPercent(shift.infoDelta)
    val isOwnPlay = shift.play.player == seat
    val isDeclaration = shift.declaredSuit != null
    val who = names[shift.play.player]
    return when {
        shift.kind == ShiftKind.CERTAINTY -> this(R.string.change_certain, total)
        bySlots == signedPercent(0.0) -> if (isOwnPlay || isDeclaration) total else this(R.string.change_indirect, total)
        // The sentence is then about the caller, so the player is always named.
        isDeclaration -> this(R.string.change_declared, total, bySlots, byInfo, who)
        isOwnPlay -> this(R.string.change_own, total, bySlots, byInfo)
        else -> this(R.string.change_other, total, bySlots, byInfo, who)
    }
}

private fun Texts.signedPercent(value: Double): String {
    val text = "%+.1f%%".format(language.locale, value * 100)
    // What rounds to zero has no sign.
    return if (text.none { it in '1'..'9' }) text.drop(1) else text.replace('-', '−')
}
