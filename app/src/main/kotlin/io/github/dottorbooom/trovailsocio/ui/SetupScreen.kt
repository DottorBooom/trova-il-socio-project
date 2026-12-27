package io.github.dottorbooom.trovailsocio.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.dottorbooom.trovailsocio.CalledCardQuestion
import io.github.dottorbooom.trovailsocio.Preferences
import io.github.dottorbooom.trovailsocio.RANKS_AS_SHOWN
import io.github.dottorbooom.trovailsocio.calledCardQuestion
import io.github.dottorbooom.trovailsocio.engine.Card
import io.github.dottorbooom.trovailsocio.engine.DEFAULT_TARGET
import io.github.dottorbooom.trovailsocio.engine.GameRules
import io.github.dottorbooom.trovailsocio.engine.GameSetup
import io.github.dottorbooom.trovailsocio.engine.HAND_SIZE
import io.github.dottorbooom.trovailsocio.engine.PLAYER_COUNT
import io.github.dottorbooom.trovailsocio.engine.PlayDirection
import io.github.dottorbooom.trovailsocio.engine.Rank
import io.github.dottorbooom.trovailsocio.engine.Suit
import io.github.dottorbooom.trovailsocio.engine.TOTAL_POINTS
import io.github.dottorbooom.trovailsocio.label
import io.github.dottorbooom.trovailsocio.labelWithArticle

private const val STEPS = 3

/** What has been chosen so far about the auction. */
private data class Call(
    val caller: Int? = null,
    val rank: Rank? = null,
    val suit: Suit? = null,
    val target: Int = DEFAULT_TARGET,
    val opener: Int? = null,
    /** The card the user said they do not have. */
    val ruledOut: Card? = null,
)

@Composable
fun SetupScreen(
    preferences: Preferences,
    onPreferences: (Preferences) -> Unit,
    onArchive: () -> Unit,
    onStart: (GameSetup, isTest: Boolean) -> Unit,
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var hand by remember { mutableStateOf(emptySet<Card>()) }
    var call by remember { mutableStateOf(Call()) }
    var isTest by rememberSaveable { mutableStateOf(false) }
    var showRules by rememberSaveable { mutableStateOf(false) }
    val players = preferences.players.mapIndexed { seat, name -> name.trim().ifEmpty { "Giocatore ${seat + 1}" } }
    val rules = preferences.rules
    val me = preferences.me

    BackHandler(enabled = step > 0) { step-- }
    if (showRules) RulesDialog(preferences, onPreferences) { showRules = false }

    val blind = rules.isFirstTrickBlind(call.rank, call.target)
    val rank = call.rank
    val suit = call.suit
    val calledCard = if (rank == null || suit == null || blind) null else Card(rank, suit)
    val question = calledCardQuestion(me, call.caller, hand, calledCard, call.ruledOut)
    val missing = when {
        step == 1 && me != null && hand.isNotEmpty() && hand.size != HAND_SIZE -> "Scegli $HAND_SIZE carte, oppure nessuna"
        step == 2 && call.caller == null -> "Scegli chi ha chiamato"
        step == 2 && call.rank == null -> "Scegli il valore chiamato"
        step == 2 && call.suit == null && !blind -> "Scegli il seme"
        step == 2 && call.opener == null -> "Scegli chi apre"
        else -> null
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                listOf("Giocatori", "Io e le mie carte", "La chiamata")[step],
                Modifier.weight(1f),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            if (step == 0) TextButton(onClick = onArchive) { Text("Archivio") }
            TextButton(onClick = { showRules = true }) { Text("Regole") }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            when (step) {
                0 -> PlayersStep(preferences, onPreferences)
                1 -> HandStep(
                    players, me, hand,
                    onMe = {
                        // The answer was somebody else's.
                        if (it != me) call = call.copy(ruledOut = null)
                        onPreferences(preferences.copy(me = it))
                    },
                ) { card ->
                    hand = if (card in hand) hand - card else if (hand.size < HAND_SIZE) hand + card else hand
                }
                else -> {
                    CallStep(players, rules, call, blind) { call = it }
                    if (calledCard != null) CalledCardAnswer(question, calledCard, call.ruledOut) { call = call.copy(ruledOut = it) }
                    Section("Archivio") { Toggle("Partita di prova", isTest) { isTest = it } }
                }
            }
        }
        Text(
            missing.orEmpty(),
            Modifier.fillMaxWidth().padding(vertical = 4.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (step > 0) OutlinedButton(onClick = { step-- }, Modifier.height(52.dp)) { Text("Indietro") }
            Button(
                onClick = {
                    if (step < STEPS - 1) {
                        step++
                    } else {
                        onStart(
                            GameSetup(
                                players = players,
                                caller = checkNotNull(call.caller),
                                calledRank = checkNotNull(call.rank),
                                calledSuit = call.suit.takeUnless { blind },
                                opener = checkNotNull(call.opener),
                                target = call.target,
                                me = me,
                                myHand = hand.takeIf { me != null && it.isNotEmpty() },
                                rules = rules,
                                iDontHaveCalledCard = call.ruledOut == calledCard &&
                                    (question == CalledCardQuestion.ASK || question == CalledCardQuestion.ASK_CALLER),
                            ),
                            isTest,
                        )
                    }
                },
                Modifier.weight(1f).height(52.dp),
                enabled = missing == null,
            ) { Text(if (step < STEPS - 1) "Avanti" else "Inizia la partita") }
        }
    }
}

@Composable
private fun PlayersStep(preferences: Preferences, onPreferences: (Preferences) -> Unit) {
    val turns = if (preferences.rules.direction == PlayDirection.CLOCKWISE) "in senso orario" else "in senso antiorario"
    Text(
        "Inserisci i nomi nell'ordine in cui siete seduti, girando in senso orario (visti dall'alto). Il gioco poi gira $turns.",
        Modifier.padding(vertical = 8.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    repeat(PLAYER_COUNT) { seat ->
        OutlinedTextField(
            value = preferences.players[seat],
            onValueChange = { name ->
                onPreferences(preferences.copy(players = preferences.players.mapIndexed { i, old -> if (i == seat) name.take(16) else old }))
            },
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            label = { Text("Giocatore ${seat + 1}") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = if (seat < PLAYER_COUNT - 1) ImeAction.Next else ImeAction.Done,
            ),
        )
    }
}

@Composable
private fun HandStep(players: List<String>, me: Int?, hand: Set<Card>, onMe: (Int?) -> Unit, onToggle: (Card) -> Unit) {
    Section("Chi sei?") {
        Choices(players.indices.toList() + null, me, { seat -> seat?.let(players::get) ?: "Solo osservatore" }, onMe)
    }
    if (me == null) return
    val highlight = MaterialTheme.colorScheme.primary
    Section("Le tue carte: ${hand.size} di $HAND_SIZE") {
        Text(
            "Facoltative, ma la stima migliora molto.",
            Modifier.padding(bottom = 8.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        CardGrid(
            Modifier.fillMaxWidth().height(365.dp),
            look = { card -> if (card in hand) CardLook(border = highlight) else CardLook(alpha = if (hand.isEmpty()) 1f else 0.6f) },
            onClick = onToggle,
        )
    }
}

@Composable
private fun CallStep(players: List<String>, rules: GameRules, call: Call, blind: Boolean, onChange: (Call) -> Unit) {
    val seats = players.indices.toList()
    Section("Chi ha chiamato?") { Choices(seats, call.caller, players::get) { onChange(call.copy(caller = it)) } }
    Section("Valore chiamato") {
        Choices(RANKS_AS_SHOWN, call.rank, { it.label.replaceFirstChar(Char::uppercase) }) { rank ->
            val canRaise = rank == Rank.TWO || !rules.raiseOnlyOnTwo
            onChange(call.copy(rank = rank, target = if (canRaise) call.target else DEFAULT_TARGET))
        }
    }
    if (call.rank == Rank.TWO || !rules.raiseOnlyOnTwo) {
        Section("Punti da fare") { Stepper(call.target, DEFAULT_TARGET..TOTAL_POINTS) { onChange(call.copy(target = it)) } }
    }
    Section("Seme") {
        if (blind) {
            Text(
                "Prima presa al buio: il seme te lo chiedo dopo le prime 5 carte.",
                Modifier.padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.primary,
            )
        } else {
            SuitChoices(call.suit) { onChange(call.copy(suit = it)) }
        }
    }
    Section("Chi apre?") { Choices(seats, call.opener, players::get) { onChange(call.copy(opener = it)) } }
}

/** Only the app knows the answer: the other players are still judged as if they did not. */
@Composable
private fun CalledCardAnswer(question: CalledCardQuestion, calledCard: Card, ruledOut: Card?, onChange: (Card?) -> Unit) {
    val note = when (question) {
        CalledCardQuestion.NONE -> return
        CalledCardQuestion.ASK -> "Ti esclude dai possibili soci. Gli altri giocatori non lo sanno."
        CalledCardQuestion.ASK_CALLER -> "Esclude che tu giochi da solo. Gli altri giocatori non lo sanno."
        CalledCardQuestion.CONTRADICTED_BY_HAND ->
            "Avevi indicato di non avere ${calledCard.labelWithArticle}, ma è tra le tue carte: vale la tua mano."
    }
    Section("La carta chiamata") {
        if (question != CalledCardQuestion.CONTRADICTED_BY_HAND) {
            Toggle("Non ho ${calledCard.labelWithArticle}", ruledOut == calledCard) { onChange(calledCard.takeIf { _ -> it }) }
        }
        Text(
            note,
            Modifier.padding(bottom = 8.dp),
            color = if (question == CalledCardQuestion.CONTRADICTED_BY_HAND) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
