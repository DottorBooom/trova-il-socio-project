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
import io.github.dottorbooom.trovailsocio.LocalTexts
import io.github.dottorbooom.trovailsocio.R
import io.github.dottorbooom.trovailsocio.call
import io.github.dottorbooom.trovailsocio.card
import io.github.dottorbooom.trovailsocio.engine.Game
import io.github.dottorbooom.trovailsocio.engine.GamePhase
import io.github.dottorbooom.trovailsocio.engine.PLAYER_COUNT
import io.github.dottorbooom.trovailsocio.engine.PartnerEstimate
import io.github.dottorbooom.trovailsocio.engine.callerSidePoints
import io.github.dottorbooom.trovailsocio.engine.callerSideWon
import io.github.dottorbooom.trovailsocio.engine.partnerKnowledge
import io.github.dottorbooom.trovailsocio.engine.percent
import io.github.dottorbooom.trovailsocio.exclusionNote
import io.github.dottorbooom.trovailsocio.holder
import io.github.dottorbooom.trovailsocio.player
import io.github.dottorbooom.trovailsocio.players
import io.github.dottorbooom.trovailsocio.points
import io.github.dottorbooom.trovailsocio.refusal
import io.github.dottorbooom.trovailsocio.theCard
import kotlinx.coroutines.delay

private val Tabs = listOf(R.string.tab_game, R.string.tab_tricks, R.string.tab_count, R.string.tab_why)

@Composable
fun GameScreen(game: Game, viewModel: GameViewModel) {
    val texts = LocalTexts.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var askNewGame by rememberSaveable { mutableStateOf(false) }
    var correcting by rememberSaveable { mutableStateOf<Int?>(null) }
    val analysis = viewModel.analysis

    if (askNewGame) {
        CloseDialog(game, onClose = viewModel::closeGame, onDismiss = { askNewGame = false })
    }
    if (viewModel.asksExclusion) {
        val calledCard = game.calledCard?.let(texts::theCard) ?: texts(R.string.the_called_card)
        AlertDialog(
            onDismissRequest = { viewModel.answerExclusion(false) },
            title = { Text(texts(R.string.called_card)) },
            text = {
                Text(texts(R.string.lack_question, calledCard, texts.exclusionNote(isCaller = game.setup.me == game.setup.caller)))
            },
            confirmButton = { TextButton(onClick = { viewModel.answerExclusion(true) }) { Text(texts(R.string.i_lack, calledCard)) } },
            dismissButton = { TextButton(onClick = { viewModel.answerExclusion(false) }) { Text(texts(R.string.skip)) } },
        )
    }
    viewModel.contradiction?.let { refused ->
        ConfirmDialog(
            texts(R.string.contradiction_title),
            texts(R.string.contradiction_text, game.calledCard?.let(texts::theCard) ?: texts(R.string.the_called_card)),
            texts(R.string.i_had_it),
            onConfirm = { viewModel.admitCalledCard(refused) }, onDismiss = viewModel::dismissContradiction,
        )
    }
    correcting?.let { index ->
        PlayerDialog(game, index, onSelect = { viewModel.correctPlayer(index, it) }, onDismiss = { correcting = null })
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 8.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(texts.call(game), Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            LanguageButton(viewModel.preferences.language) { viewModel.updatePreferences(viewModel.preferences.copy(language = it)) }
            TextButton(onClick = { if (game.phase == GamePhase.FINISHED) viewModel.closeGame() else askNewGame = true }) { Text(texts(R.string.new_short)) }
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
                    modifier = Modifier.height(48.dp),
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ) { OneLineText(texts(title), Modifier.padding(horizontal = 2.dp), MaterialTheme.typography.titleSmall) }
            }
        }
    }
}

/** Before leaving a game that is not finished. Asks who the partner was, unless it is already certain. */
@Composable
private fun CloseDialog(game: Game, onClose: (Int?) -> Unit, onDismiss: () -> Unit) {
    val texts = LocalTexts.current
    val knowledge = game.partnerKnowledge
    if (game.completedTricks.isEmpty()) {
        return ConfirmDialog(
            texts(R.string.new_game), texts(R.string.close_without_trick), texts(R.string.new_game),
            onConfirm = { onClose(null) }, onDismiss = onDismiss,
        )
    }
    if (knowledge.holder != null) {
        return ConfirmDialog(
            texts(R.string.new_game), texts(R.string.close_to_archive), texts(R.string.new_game),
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
        title = { Text(texts(R.string.who_was_partner)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(texts(R.string.who_was_partner_note))
                Choices(knowledge.possibleHolders.toList(), null, { texts.holder(setup.players, setup.caller, it) }) { close(it) }
            }
        },
        confirmButton = { TextButton(onClick = { close(null) }) { Text(texts(R.string.skip_unknown)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(texts(R.string.cancel)) } },
    )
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
            FilledTonalButton(onClick = viewModel::undo, enabled = game.canUndo) { Text(LocalTexts.current(R.string.undo)) }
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
    val texts = LocalTexts.current
    val setup = game.setup
    val names = texts.players(setup.players)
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
                OneLineText(
                    when (seat) {
                        setup.caller -> texts(R.string.alone_player, names[seat])
                        setup.me -> texts(R.string.player_me, names[seat])
                        else -> names[seat]
                    },
                    Modifier.width(128.dp).padding(end = 8.dp),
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
    val texts = LocalTexts.current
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
                OneLineText(
                    texts.player(game.setup.players[seat]),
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
                    if (isWinning) texts(if (current != null) R.string.winning else R.string.has_won) else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun StatusText(game: Game, viewModel: GameViewModel, modifier: Modifier) {
    val texts = LocalTexts.current
    val refusal = viewModel.refusal
    LaunchedEffect(refusal) {
        if (refusal != null) {
            delay(3500)
            viewModel.dismissRefusal()
        }
    }
    val players = texts.players(game.setup.players)
    val lastWinner = game.tricks.lastOrNull()?.takeIf { it.isComplete && it.winner != null }
    val status = when (game.phase) {
        GamePhase.PLAYING -> {
            val turn = game.currentPlayer?.let { if (it == game.setup.me) texts(R.string.your_turn) else texts(R.string.turn_of, players[it]) }
            val previous = lastWinner?.let { texts(R.string.last_trick, players[it.winner!!], texts.points(it.points)) }
            listOfNotNull(previous, turn).joinToString(" ")
        }
        GamePhase.AWAITING_SUIT -> texts(R.string.blind_trick_over)
        GamePhase.FINISHED -> texts(R.string.game_over)
    }
    Text(
        refusal?.let(texts::refusal) ?: status,
        modifier.padding(end = 8.dp),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        color = if (refusal != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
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
    val texts = LocalTexts.current
    Column(Modifier.padding(horizontal = 4.dp)) {
        Text(
            texts(R.string.which_suit, texts.player(game.setup.players[game.setup.caller])),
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
    val texts = LocalTexts.current
    val caller = texts.player(setup.players[setup.caller])
    val points = texts.points(game.callerSidePoints(holder))
    val result = if (holder == setup.caller) {
        texts(R.string.result_alone, caller, points, setup.target)
    } else {
        texts(R.string.result_pair, caller, texts.player(setup.players[holder]), points, setup.target)
    }
    Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            texts(if (game.callerSideWon == true) R.string.caller_wins else R.string.opponents_win),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
        )
        Text(result, style = MaterialTheme.typography.bodyLarge)
        FilledTonalButton(onClick = { viewModel.closeGame() }) { Text(texts(R.string.new_game)) }
        Text(
            texts(R.string.result_archived),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun PlayerDialog(game: Game, playIndex: Int, onSelect: (Int) -> Unit, onDismiss: () -> Unit) {
    val play = game.plays.getOrNull(playIndex) ?: return
    val texts = LocalTexts.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(texts(R.string.who_played, texts.card(play.card))) },
        text = {
            Choices(game.setup.players.indices.toList(), play.player, { texts.player(game.setup.players[it]) }) {
                onDismiss()
                if (it != play.player) onSelect(it)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(texts(R.string.close)) } },
    )
}
