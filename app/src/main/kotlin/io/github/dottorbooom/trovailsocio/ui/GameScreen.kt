package io.github.dottorbooom.trovailsocio.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.dottorbooom.trovailsocio.GameViewModel
import io.github.dottorbooom.trovailsocio.engine.Game
import io.github.dottorbooom.trovailsocio.engine.GamePhase
import io.github.dottorbooom.trovailsocio.engine.PLAYER_COUNT
import io.github.dottorbooom.trovailsocio.engine.PartnerEstimate
import io.github.dottorbooom.trovailsocio.engine.callerSidePoints
import io.github.dottorbooom.trovailsocio.engine.callerSideWon
import io.github.dottorbooom.trovailsocio.engine.partnerKnowledge
import io.github.dottorbooom.trovailsocio.engine.percent
import io.github.dottorbooom.trovailsocio.exclusionNote
import io.github.dottorbooom.trovailsocio.holderLabel
import io.github.dottorbooom.trovailsocio.label
import io.github.dottorbooom.trovailsocio.labelWithArticle
import kotlinx.coroutines.delay

private val Tabs = listOf("Partita", "Prese", "Conteggio", "Perché")

@Composable
fun GameScreen(game: Game, viewModel: GameViewModel) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var askNewGame by rememberSaveable { mutableStateOf(false) }
    var correcting by rememberSaveable { mutableStateOf<Int?>(null) }
    val analysis = viewModel.analysis

    if (askNewGame) {
        CloseDialog(game, onClose = viewModel::closeGame, onDismiss = { askNewGame = false })
    }
    if (viewModel.asksExclusion) {
        val calledCard = game.calledCard?.labelWithArticle
        AlertDialog(
            onDismissRequest = { viewModel.answerExclusion(false) },
            title = { Text("La carta chiamata") },
            text = {
                Text(
                    "Se non hai $calledCard puoi dirlo all'app. " + exclusionNote(isCaller = game.setup.me == game.setup.caller) +
                        " Se ce l'hai, o preferisci non dirlo, salta.",
                )
            },
            confirmButton = { TextButton(onClick = { viewModel.answerExclusion(true) }) { Text("Non ho $calledCard") } },
            dismissButton = { TextButton(onClick = { viewModel.answerExclusion(false) }) { Text("Salta") } },
        )
    }
    viewModel.contradiction?.let { refused ->
        ConfirmDialog(
            "Hai la carta chiamata?",
            "Hai indicato di non avere ${game.calledCard?.labelWithArticle ?: "la carta chiamata"}, ma così risulterebbe in mano tua.",
            "Ce l'avevo io",
            onConfirm = { viewModel.admitCalledCard(refused) }, onDismiss = viewModel::dismissContradiction,
        )
    }
    correcting?.let { index ->
        PlayerDialog(game, index, onSelect = { viewModel.correctPlayer(index, it) }, onDismiss = { correcting = null })
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 8.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(callSummary(game), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            TextButton(onClick = { if (game.phase == GamePhase.FINISHED) viewModel.closeGame() else askNewGame = true }) { Text("Nuova") }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                0 -> TableTab(game, analysis?.current, viewModel) { correcting = it }
                1 -> TricksTab(game) { correcting = it }
                2 -> CountTab(game, analysis?.current)
                else -> WhyTab(game, analysis)
            }
        }
        PrimaryTabRow(selectedTabIndex = tab) {
            Tabs.forEachIndexed { index, title ->
                Tab(
                    selected = tab == index,
                    onClick = { tab = index },
                    text = { Text(title, maxLines = 1, softWrap = false) },
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Before leaving a game that is not finished. Asks who the partner was, unless it is already certain. */
@Composable
private fun CloseDialog(game: Game, onClose: (Int?) -> Unit, onDismiss: () -> Unit) {
    val knowledge = game.partnerKnowledge
    if (game.completedTricks.isEmpty()) {
        return ConfirmDialog(
            "Nuova partita", "Non c'è ancora una presa completa: la partita in corso andrà persa. I nomi restano salvati.", "Nuova partita",
            onConfirm = { onClose(null) }, onDismiss = onDismiss,
        )
    }
    if (knowledge.holder != null) {
        return ConfirmDialog(
            "Nuova partita", "La partita in corso si chiude e resta nell'archivio.", "Nuova partita",
            onConfirm = { onClose(null) }, onDismiss = onDismiss,
        )
    }
    val setup = game.setup
    fun close(holder: Int?) {
        onDismiss()
        onClose(holder)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Chi era il socio?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("La partita si chiude e resta nell'archivio. Potrai cambiare la risposta anche dopo.")
                Choices(knowledge.possibleHolders.toList(), null, { holderLabel(setup.players, setup.caller, it) }) { close(it) }
            }
        },
        confirmButton = { TextButton(onClick = { close(null) }) { Text("Salta / non so") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } },
    )
}

private fun callSummary(game: Game): String {
    val setup = game.setup
    val card = game.calledCard?.label ?: "${setup.calledRank.label} al buio"
    return "${setup.players[setup.caller]} chiama $card · ${setup.target}"
}

@Composable
private fun TableTab(game: Game, estimate: PartnerEstimate?, viewModel: GameViewModel, onCorrect: (Int) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Probabilities(game, estimate)
        TrickView(game, onCorrect)
        Row(
            Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusText(game, viewModel, Modifier.weight(1f))
            FilledTonalButton(onClick = viewModel::undo, enabled = game.canUndo) { Text("Annulla") }
        }
        when (game.phase) {
            GamePhase.PLAYING -> PlayGrid(game, viewModel)
            GamePhase.AWAITING_SUIT -> SuitDeclaration(game, viewModel)
            GamePhase.FINISHED -> Result(game, viewModel)
        }
    }
}

/** A bar for each possible partner; the caller's row is about playing alone. */
@Composable
private fun Probabilities(game: Game, estimate: PartnerEstimate?) {
    val setup = game.setup
    val seats = setup.turnOrderFrom(setup.caller)
    // Nobody stands out while the first two are, in practice, level.
    val best = estimate?.mostLikelyPartner?.takeIf { favorite ->
        val others = setup.players.indices - setOf(favorite, setup.caller)
        estimate.holderProbabilities[favorite] - others.maxOf { estimate.holderProbabilities[it] } >= 0.01
    }
    Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (seat in seats.drop(1) + seats.first()) {
            val isCaller = seat == setup.caller
            val value = estimate?.holderProbabilities?.get(seat) ?: 0.0
            val shown by animateFloatAsState(value.toFloat(), label = "probability")
            val color = when {
                isCaller -> MaterialTheme.colorScheme.outline
                seat == best -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.secondary
            }
            Row(Modifier.height(24.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (isCaller) "Da solo (${setup.players[seat]})" else setup.players[seat] + if (seat == setup.me) " (io)" else "",
                    Modifier.width(128.dp).padding(end = 8.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isCaller) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    fontWeight = if (seat == best) FontWeight.Bold else FontWeight.Normal,
                )
                Box(Modifier.weight(1f).height(12.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(shown.coerceIn(0f, 1f)).background(color))
                }
                Text(
                    if (estimate == null) "…" else percent(value),
                    Modifier.width(54.dp),
                    textAlign = TextAlign.End,
                    color = color,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/** The trick in progress or, between tricks, the one just finished. */
@Composable
private fun TrickView(game: Game, onCorrect: (Int) -> Unit) {
    val current = game.currentTrick
    val trick = current ?: game.tricks.lastOrNull()?.takeIf { game.phase != GamePhase.PLAYING }
    val plays = trick?.plays.orEmpty()
    val winner = if (current != null) game.currentLeader?.player else trick?.winner
    val opener = trick?.opener ?: game.currentPlayer ?: game.setup.opener
    val waiting = game.setup.turnOrderFrom(opener).filter { seat -> plays.none { it.player == seat } }
    val firstIndex = (if (trick == null) game.tricks.size else game.tricks.lastIndex) * PLAYER_COUNT
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (plays.map { it.player } + waiting).forEachIndexed { position, seat ->
            val play = plays.getOrNull(position)
            val isNext = seat == game.currentPlayer
            val isWinning = seat == winner
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    game.setup.players[seat],
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isNext || isWinning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val size = Modifier.padding(vertical = 2.dp).height(104.dp).width(55.dp)
                if (play == null) {
                    EmptyCard(isNext, size)
                } else {
                    val shape = RoundedCornerShape(12)
                    val border = if (isWinning) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape) else Modifier
                    CardFace(play.card, size.clip(shape).clickable { onCorrect(firstIndex + position) }.then(border))
                }
                Text(
                    if (isWinning) (if (current != null) "vince" else "ha preso") else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun StatusText(game: Game, viewModel: GameViewModel, modifier: Modifier) {
    val message = viewModel.message
    LaunchedEffect(message) {
        if (message != null) {
            delay(3500)
            viewModel.dismissMessage()
        }
    }
    val players = game.setup.players
    val lastWinner = game.tricks.lastOrNull()?.takeIf { it.isComplete && it.winner != null }
    val status = when (game.phase) {
        GamePhase.PLAYING -> {
            val turn = game.currentPlayer?.let { if (it == game.setup.me) "Tocca a te" else "Tocca a ${players[it]}" }.orEmpty()
            val previous = lastWinner?.let { "${players[it.winner!!]} ha preso ${it.points} punti. " }.orEmpty()
            previous + turn
        }
        GamePhase.AWAITING_SUIT -> "Presa al buio finita"
        GamePhase.FINISHED -> "Partita finita"
    }
    Text(
        message ?: status,
        modifier.padding(end = 8.dp),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        color = if (message != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.Medium,
    )
}

@Composable
private fun PlayGrid(game: Game, viewModel: GameViewModel) {
    val played = game.plays.map { it.card }.toSet()
    val myHand = game.setup.myHand
    val isMyTurn = game.currentPlayer == game.setup.me
    val highlight = MaterialTheme.colorScheme.primary
    CardGrid(
        Modifier.fillMaxSize(),
        look = { card ->
            when {
                card in played -> CardLook(alpha = 0.1f)
                myHand == null -> CardLook()
                card in myHand -> if (isMyTurn) CardLook(border = highlight) else CardLook(alpha = 0.4f, border = highlight.copy(alpha = 0.5f))
                else -> CardLook(alpha = if (isMyTurn) 0.4f else 1f)
            }
        },
        onClick = viewModel::play,
    )
}

@Composable
private fun SuitDeclaration(game: Game, viewModel: GameViewModel) {
    Column(Modifier.padding(horizontal = 4.dp)) {
        Text(
            "Che seme dichiara ${game.setup.players[game.setup.caller]}?",
            Modifier.padding(bottom = 8.dp),
            style = MaterialTheme.typography.titleLarge,
        )
        SuitChoices(null, viewModel::declareSuit)
    }
}

@Composable
private fun Result(game: Game, viewModel: GameViewModel) {
    val setup = game.setup
    val holder = game.partnerKnowledge.holder ?: return
    val caller = setup.players[setup.caller]
    val points = game.callerSidePoints(holder)
    val side = if (holder == setup.caller) "$caller, da solo," else "$caller e ${setup.players[holder]}"
    val verb = if (holder == setup.caller) "ha fatto" else "hanno fatto"
    Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            if (game.callerSideWon == true) "Vince il chiamante!" else "Vincono gli avversari!",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
        )
        Text("$side $verb $points punti su ${setup.target} necessari.", style = MaterialTheme.typography.bodyLarge)
        FilledTonalButton(onClick = { viewModel.closeGame() }) { Text("Nuova partita") }
        Text(
            "La partita resta nell'archivio, da cui puoi esportarla.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun PlayerDialog(game: Game, playIndex: Int, onSelect: (Int) -> Unit, onDismiss: () -> Unit) {
    val play = game.plays.getOrNull(playIndex) ?: return
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Chi ha giocato ${play.card.label}?") },
        text = {
            Choices(game.setup.players.indices.toList(), play.player, game.setup.players::get) {
                onDismiss()
                if (it != play.player) onSelect(it)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Chiudi") } },
    )
}
