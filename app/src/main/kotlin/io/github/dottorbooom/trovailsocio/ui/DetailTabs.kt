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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.dottorbooom.trovailsocio.Analysis
import io.github.dottorbooom.trovailsocio.LocalTexts
import io.github.dottorbooom.trovailsocio.R
import io.github.dottorbooom.trovailsocio.RANKS_AS_SHOWN
import io.github.dottorbooom.trovailsocio.engine.Card as PlayingCard
import io.github.dottorbooom.trovailsocio.engine.Game
import io.github.dottorbooom.trovailsocio.engine.PLAYER_COUNT
import io.github.dottorbooom.trovailsocio.engine.PartnerEstimate
import io.github.dottorbooom.trovailsocio.engine.callerSidePoints
import io.github.dottorbooom.trovailsocio.engine.myRemainingCards
import io.github.dottorbooom.trovailsocio.engine.partnerKnowledge
import io.github.dottorbooom.trovailsocio.engine.percent
import io.github.dottorbooom.trovailsocio.engine.pointsByPlayer
import io.github.dottorbooom.trovailsocio.engine.remainingCards
import io.github.dottorbooom.trovailsocio.engine.remainingLoads
import io.github.dottorbooom.trovailsocio.engine.remainingTrumps
import io.github.dottorbooom.trovailsocio.estimateDetails
import io.github.dottorbooom.trovailsocio.explain
import io.github.dottorbooom.trovailsocio.holder
import io.github.dottorbooom.trovailsocio.player
import io.github.dottorbooom.trovailsocio.points
import kotlin.math.roundToInt

@Composable
private fun Hint(text: String) =
    Text(text, Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)

/** The tricks so far, the latest first. Tapping a card corrects who played it. */
@Composable
fun TricksTab(game: Game, onCorrect: (Int) -> Unit) {
    val texts = LocalTexts.current
    if (game.tricks.isEmpty()) return Hint(texts(R.string.tricks_hint))
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(game.tricks.indices.reversed().toList()) { index ->
            val trick = game.tricks[index]
            val winner = trick.winner
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp)) {
                    val outcome = when {
                        winner != null ->
                            texts(R.string.trick_won, index + 1, texts.player(game.setup.players[winner]), texts.points(trick.points))
                        trick.isComplete -> texts(R.string.trick_undecided, index + 1)
                        else -> texts(R.string.trick_in_progress, index + 1)
                    }
                    Text(outcome, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        trick.plays.forEachIndexed { position, play ->
                            Column(Modifier.width(60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                CardFace(
                                    play.card,
                                    Modifier.width(40.dp).height(76.dp).clickable { onCorrect(index * PLAYER_COUNT + position) },
                                )
                                OneLineText(
                                    texts.player(game.setup.players[play.player]),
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
    val texts = LocalTexts.current
    val mine = game.myRemainingCards.orEmpty().toSet()
    val points = game.pointsByPlayer
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 4.dp)) {
        Section(texts(R.string.points_won)) {
            game.setup.players.forEachIndexed { seat, name -> Line(texts.player(name), "${points[seat]}") }
        }
        Section(texts(R.string.teams)) {
            val holder = game.partnerKnowledge.holder
            // Until the partner is known, the average over all the possible ones.
            val callerSide = holder?.let { game.callerSidePoints(it).toDouble() }
                ?: estimate?.holderProbabilities?.withIndex()?.sumOf { (seat, p) -> p * game.callerSidePoints(seat) }
            if (callerSide != null) {
                val caller = callerSide.roundToInt()
                val others = points.sum() - caller
                val isCertain = holder != null
                Line(
                    texts(R.string.caller_and_partner),
                    texts(if (isCertain) R.string.points_of else R.string.points_of_about, caller, game.setup.target),
                )
                Line(texts(R.string.opponents), if (isCertain) "$others" else texts(R.string.points_about, others))
                if (!isCertain) Hint(texts(R.string.teams_estimated))
            }
        }
        CardSection(texts(R.string.trumps_out), game.remainingTrumps, mine)
        CardSection(texts(R.string.loads_out), game.remainingLoads, mine)
        Section(texts(R.string.cards_left, game.remainingCards.size)) {
            if (mine.isNotEmpty()) Text(texts(R.string.cards_left_mine, mine.size), color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    val texts = LocalTexts.current
    if (cards == null) return Section(title) { Hint(texts(R.string.suit_not_declared)) }
    val (own, others) = cards.sortedBy { RANKS_AS_SHOWN.indexOf(it.rank) }.partition { it in mine }
    val heading =
        if (own.isEmpty()) texts(R.string.cards_out, title, others.size) else texts(R.string.cards_out_and_mine, title, others.size, own.size)
    Section(heading) {
        (others + own).chunked(8).forEach { row ->
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                row.forEach { CardFace(it, Modifier.width(38.dp).height(72.dp)) }
            }
        }
    }
}

@Composable
fun WhyTab(game: Game, analysis: Analysis?) {
    val texts = LocalTexts.current
    if (analysis == null) return Hint(texts(R.string.calculating))
    // The analysis may be a moment behind: explain the game it refers to.
    val analyzed = analysis.game
    val setup = game.setup
    val isSettled = analyzed.partnerKnowledge.holder != null
    val estimate = analysis.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!isSettled && analyzed.plays.isNotEmpty()) {
            Hint(texts(R.string.why_hint))
        }
        val seats = setup.players.indices.sortedByDescending { estimate.holderProbabilities[it] }
        for (seat in seats) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row {
                        Text(texts.holder(setup.players, setup.caller, seat), Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        Text(
                            percent(estimate.holderProbabilities[seat]),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    val explanation = texts.explain(analyzed, analysis.timeline, seat)
                    explanation.certainty?.let { Text(it) }
                    if (explanation.shifts.isEmpty() && explanation.certainty == null && !isSettled) {
                        Text(texts(R.string.why_nothing), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    explanation.shifts.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
        Text(
            texts.estimateDetails(analysis.millis, estimate),
            Modifier.fillMaxWidth().padding(vertical = 4.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
        )
    }
}
