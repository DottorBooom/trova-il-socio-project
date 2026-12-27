package io.github.dottorbooom.trovailsocio

import io.github.dottorbooom.trovailsocio.engine.BlindFirstTrick
import io.github.dottorbooom.trovailsocio.engine.Card
import io.github.dottorbooom.trovailsocio.engine.GamePhase
import io.github.dottorbooom.trovailsocio.engine.IllegalMove
import io.github.dottorbooom.trovailsocio.engine.OutcomeSource
import io.github.dottorbooom.trovailsocio.engine.PlayDirection
import io.github.dottorbooom.trovailsocio.engine.PlayEffect
import io.github.dottorbooom.trovailsocio.engine.Rank
import io.github.dottorbooom.trovailsocio.engine.Shift
import io.github.dottorbooom.trovailsocio.engine.Suit
import io.github.dottorbooom.trovailsocio.engine.describeChange
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

val Suit.label: String get() = name.lowercase(Locale.ROOT)

val Rank.label: String
    get() = when (this) {
        Rank.ACE -> "asso"
        Rank.THREE -> "3"
        Rank.KING -> "re"
        Rank.KNIGHT -> "cavallo"
        Rank.JACK -> "fante"
        Rank.SEVEN -> "7"
        Rank.SIX -> "6"
        Rank.FIVE -> "5"
        Rank.FOUR -> "4"
        Rank.TWO -> "2"
    }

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

/** The mark in the corner of the card. */
val Rank.short: String
    get() = when (this) {
        Rank.ACE -> "A"
        Rank.KING -> "R"
        Rank.KNIGHT -> "C"
        Rank.JACK -> "F"
        else -> label
    }

val Card.label: String get() = "${rank.label} di ${suit.label}"

val Card.labelWithArticle: String get() = if (rank == Rank.ACE) "l'$label" else "il $label"

val PlayDirection.label: String
    get() = when (this) {
        PlayDirection.CLOCKWISE -> "Orario"
        PlayDirection.COUNTERCLOCKWISE -> "Antiorario"
    }

val BlindFirstTrick.label: String
    get() = when (this) {
        BlindFirstTrick.NEVER -> "Mai"
        BlindFirstTrick.HIGH_BID_ON_TWO -> "Con il 2"
        BlindFirstTrick.ALWAYS -> "Sempre"
    }

val IllegalMove.message: String
    get() = when (this) {
        IllegalMove.CARD_ALREADY_PLAYED -> "Questa carta è già uscita"
        IllegalMove.PLAYER_ALREADY_IN_TRICK -> "Questo giocatore ha già giocato in questa presa"
        IllegalMove.CARD_NOT_IN_MY_HAND -> "Tocca a te, ma questa carta non è nella tua mano"
        IllegalMove.CARD_IS_IN_MY_HAND -> "Questa carta è nella tua mano"
        IllegalMove.SUIT_NOT_DECLARED -> "Prima indica il seme dichiarato"
        IllegalMove.SUIT_DECLARATION_NOT_EXPECTED -> "Il seme si dichiara dopo la prima presa"
        IllegalMove.GAME_FINISHED -> "La partita è finita"
        IllegalMove.NO_SUCH_PLAY, IllegalMove.NO_SUCH_PLAYER -> "Correzione non valida"
        IllegalMove.CALLED_CARD_RULED_OUT -> "Hai indicato di non avere la carta chiamata"
    }

/** What saying "I don't have the called card" does. The same before the game and after a blind trick. */
fun exclusionNote(isCaller: Boolean): String =
    (if (isCaller) "Esclude che tu giochi da solo." else "Ti esclude dai possibili soci.") + " Gli altri giocatori non lo sanno."

/** A player as a possible holder of the called card: for the caller, that means playing alone. */
fun holderLabel(players: List<String>, caller: Int, seat: Int): String = players[seat] + if (seat == caller) " da solo" else ""

/** Who had the called card in an archived game, and how it is known. */
fun ArchivedGame.outcomeText(): String {
    val holder = export.holder ?: return "Socio sconosciuto"
    val caller = export.game.setup.caller
    val who = if (holder == caller) "${names[caller]} era da solo" else "Socio: ${names[holder]}"
    return who + if (export.source == OutcomeSource.DECLARED_AT_END) " (indicato da te)" else ""
}

fun ArchivedGame.callText(): String {
    val setup = export.game.setup
    val card = export.game.calledCard?.label ?: "${setup.calledRank.label} al buio"
    return "${names[setup.caller]} chiama $card · ${setup.target}"
}

fun ArchivedGame.dateText(zone: ZoneId = ZoneId.systemDefault()): String {
    val seconds = export.record.startedAtEpochSec ?: export.endedAtEpochSec ?: return "Data sconosciuta"
    return DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ITALY).withZone(zone).format(Instant.ofEpochSecond(seconds))
}

/** What to know before using the game to judge the estimates. */
fun ArchivedGame.notes(): List<String> = listOfNotNull(
    "interrotta".takeIf { export.game.phase != GamePhase.FINISHED },
    "corretta".takeIf { export.record.hasCorrections },
    "prova".takeIf { export.record.isTest },
)

/** One sentence about a play that moved the probability of [seat]. */
fun Shift.explain(players: List<String>, caller: Int, seat: Int): String {
    val card = play.card
    val isLoad = card.rank.isLoad
    val callerName = players[caller]
    val action = when (effect) {
        PlayEffect.LEADS -> "ha aperto con ${card.label}"
        PlayEffect.TAKES_FROM_CALLER -> "ha superato $callerName con ${card.label}"
        PlayEffect.TAKES_FROM_OTHER -> "ha preso con ${card.label} mentre $callerName non stava vincendo"
        PlayEffect.LEAVES_TO_CALLER -> when {
            isLoad -> "ha caricato ${card.label} sulla presa di $callerName"
            card.points > 0 -> "ha dato ${card.label} (${card.points} punti) a $callerName"
            else -> "ha lasciato la presa a $callerName senza dare punti (${card.label})"
        }
        PlayEffect.LEAVES_TO_OTHER -> when {
            isLoad -> "ha caricato ${card.label} su un avversario di $callerName"
            card.points > 0 -> "ha dato ${card.label} (${card.points} punti) a un avversario di $callerName"
            else -> "ha giocato liscio ${card.label} su un avversario di $callerName"
        }
    }.let { if (play.player == caller) it.replace(" di $callerName", " suo").replace(callerName, "il chiamante") else it }
    val last = if (isLastToPlay) ", da ultimo" else ""
    val who = players[play.player]
    val declared = declaredSuit
    val sentence = when {
        declared != null -> "$callerName ha dichiarato ${declared.label} dopo la presa al buio"
        // Without a trump, nobody could tell whose trick it was.
        isBlind -> "$who ha giocato ${card.label} al buio"
        else -> "$who $action$last"
    }
    return "$sentence: ${describeChange(players, seat)}"
}
