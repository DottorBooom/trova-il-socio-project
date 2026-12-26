package io.github.dottorbooom.trovailsocio.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.dottorbooom.trovailsocio.Analysis
import io.github.dottorbooom.trovailsocio.RANKS_AS_SHOWN
import io.github.dottorbooom.trovailsocio.engine.Game
import io.github.dottorbooom.trovailsocio.engine.PLAYER_COUNT
import io.github.dottorbooom.trovailsocio.engine.PartnerEstimate
import io.github.dottorbooom.trovailsocio.engine.biggestShifts
import io.github.dottorbooom.trovailsocio.engine.callerSidePoints
import io.github.dottorbooom.trovailsocio.engine.myRemainingCards
import io.github.dottorbooom.trovailsocio.engine.partnerKnowledge
import io.github.dottorbooom.trovailsocio.engine.pointsByPlayer
import io.github.dottorbooom.trovailsocio.engine.remainingCards
import io.github.dottorbooom.trovailsocio.engine.remainingLoads
import io.github.dottorbooom.trovailsocio.engine.remainingTrumps
import io.github.dottorbooom.trovailsocio.explain
import io.github.dottorbooom.trovailsocio.percent
import kotlin.math.roundToInt
import io.github.dottorbooom.trovailsocio.engine.Card as PlayingCard

@Composable
private fun Hint(text: String) =
    Text(text, Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)

/** The tricks so far, the latest first. Tapping a card corrects who played it. */
@Composable
fun TricksTab(game: Game, onCorrect: (Int) -> Unit) {
    if (game.tricks.isEmpty()) return Hint("Qui vedrai le prese, dalla più recente.")
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(game.tricks.indices.reversed().toList()) { index ->
            val trick = game.tricks[index]
            val winner = trick.winner
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp)) {
                    val outcome = when {
                        winner != null -> "${game.setup.players[winner]} prende ${trick.points} punti"
                        trick.isComplete -> "si decide con il seme"
                        else -> "in corso"
                    }
                    Text("Presa ${index + 1}: $outcome", fontWeight = FontWeight.SemiBold)
                    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        trick.plays.forEachIndexed { position, play ->
                            Column(Modifier.width(56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                CardFace(
                                    play.card,
                                    Modifier.width(40.dp).height(76.dp).clickable { onCorrect(index * PLAYER_COUNT + position) },
                                )
                                Text(
                                    game.setup.players[play.player],
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (play.player == winner) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CountTab(game: Game, estimate: PartnerEstimate?) {
    val players = game.setup.players
    val mine = game.myRemainingCards.orEmpty().toSet()
    val points = game.pointsByPlayer
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 4.dp)) {
        Section("Punti presi") {
            players.forEachIndexed { seat, name -> Line(name, "${points[seat]}") }
        }
        Section("Squadre") {
            val holder = game.partnerKnowledge.holder
            // Until the partner is known, the average over all the possible ones.
            val callerSide = holder?.let { game.callerSidePoints(it).toDouble() }
                ?: estimate?.holderProbabilities?.withIndex()?.sumOf { (seat, p) -> p * game.callerSidePoints(seat) }
            if (callerSide != null) {
                val about = if (holder == null) "circa " else ""
                val caller = callerSide.roundToInt()
                Line("Chiamante e socio", "$about$caller su ${game.setup.target}")
                Line("Avversari", "$about${points.sum() - caller}")
                if (holder == null) Hint("Stima: il socio non è ancora certo.")
            }
        }
        CardSection("Briscole ancora fuori", game.remainingTrumps, mine)
        CardSection("Carichi ancora fuori", game.remainingLoads, mine)
        Section("Carte ancora da giocare: ${game.remainingCards.size}") {
            if (mine.isNotEmpty()) Text("Di cui tue: ${mine.size}", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Line(name: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(name, Modifier.weight(1f))
        Text(value, fontWeight = FontWeight.Bold)
    }
}

/** The cards of others first, then those in the user's hand. */
@Composable
private fun CardSection(title: String, cards: List<PlayingCard>?, mine: Set<PlayingCard>) {
    if (cards == null) return Section(title) { Hint("Il seme non è ancora stato dichiarato.") }
    val (own, others) = cards.sortedBy { RANKS_AS_SHOWN.indexOf(it.rank) }.partition { it in mine }
    Section("$title: ${others.size}" + if (own.isEmpty()) "" else " (e ${own.size} in mano tua)") {
        (others + own).chunked(8).forEach { row ->
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                row.forEach { CardFace(it, Modifier.width(38.dp).height(72.dp)) }
            }
        }
    }
}

@Composable
fun WhyTab(game: Game, analysis: Analysis?) {
    if (analysis == null) return Hint("Sto calcolando…")
    // The analysis may be a moment behind: explain the game it refers to.
    val analyzed = analysis.game
    val setup = game.setup
    val knowledge = analyzed.partnerKnowledge
    val estimate = analysis.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val seats = setup.players.indices.sortedByDescending { estimate.holderProbabilities[it] }
        for (seat in seats) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val name = setup.players[seat] + if (seat == setup.caller) " da solo" else ""
                    Row {
                        Text(name, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        Text(
                            percent(estimate.holderProbabilities[seat]),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    val isRuledOutByHand = setup.myHand != null && seat == setup.me && knowledge.holder != seat
                    val calledCardPlayer = analyzed.plays.find { it.card == analyzed.calledCard }?.player
                    val certainty = when {
                        isRuledOutByHand -> "La carta chiamata non è nella tua mano."
                        knowledge.holder != seat -> null
                        calledCardPlayer == seat -> "Ha giocato la carta chiamata: è certo."
                        setup.me == seat -> "La carta chiamata è nella tua mano."
                        else -> "Nessun altro può avere la carta chiamata."
                    }
                    certainty?.let { Text(it) }
                    if (isRuledOutByHand || knowledge.holder != null) return@Column
                    val shifts = analyzed.biggestShifts(analysis.timeline, seat)
                    if (shifts.isEmpty()) {
                        Text("Nessuna giocata ha ancora spostato la stima.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    shifts.forEach { Text("• " + it.explain(setup.players, setup.caller, seat), style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
    }
}
