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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.dottorbooom.trovailsocio.CalledCardQuestion
import io.github.dottorbooom.trovailsocio.LocalTexts
import io.github.dottorbooom.trovailsocio.Preferences
import io.github.dottorbooom.trovailsocio.R
import io.github.dottorbooom.trovailsocio.RANKS_AS_SHOWN
import io.github.dottorbooom.trovailsocio.calledCardQuestion
import io.github.dottorbooom.trovailsocio.defaultPlayerName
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
import io.github.dottorbooom.trovailsocio.exclusionNote
import io.github.dottorbooom.trovailsocio.players
import io.github.dottorbooom.trovailsocio.rank
import io.github.dottorbooom.trovailsocio.theCard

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
    val texts = LocalTexts.current
    var step by rememberSaveable { mutableIntStateOf(0) }
    var hand by remember { mutableStateOf(emptySet<Card>()) }
    var call by remember { mutableStateOf(Call()) }
    var isTest by rememberSaveable { mutableStateOf(false) }
    var showRules by rememberSaveable { mutableStateOf(false) }
    val players = preferences.players.mapIndexed { seat, name -> name.trim().ifEmpty { defaultPlayerName(seat) } }
    val shownPlayers = texts.players(players)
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
        step == 1 && me != null && hand.isNotEmpty() && hand.size != HAND_SIZE -> texts(R.string.hand_incomplete, HAND_SIZE)
        step == 2 && call.caller == null -> texts(R.string.choose_caller)
        step == 2 && call.rank == null -> texts(R.string.choose_rank)
        step == 2 && call.suit == null && !blind -> texts(R.string.choose_suit)
        step == 2 && call.opener == null -> texts(R.string.choose_leader)
        else -> null
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp)) {
        val title = listOf(R.string.players_title, R.string.hand_title, R.string.call_title)[step]
        TopBar(texts(title), Modifier.padding(top = 8.dp)) {
            if (step == 0) TextButton(onClick = onArchive) { Text(texts(R.string.archive)) }
            TextButton(onClick = { showRules = true }) { Text(texts(R.string.rules)) }
            LanguageButton(preferences.language) { onPreferences(preferences.copy(language = it)) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            when (step) {
                0 -> PlayersStep(preferences, onPreferences)
                1 -> HandStep(
                    shownPlayers, me, hand,
                    onMe = {
                        // The answer was somebody else's.
                        if (it != me) call = call.copy(ruledOut = null)
                        onPreferences(preferences.copy(me = it))
                    },
                ) { card ->
                    hand = if (card in hand) hand - card else if (hand.size < HAND_SIZE) hand + card else hand
                }
                else -> {
                    CallStep(shownPlayers, rules, call, blind) { call = it }
                    if (calledCard != null) CalledCardAnswer(question, calledCard, call.ruledOut) { call = call.copy(ruledOut = it) }
                    Section(texts(R.string.archive)) { Toggle(texts(R.string.trial_game), isTest) { isTest = it } }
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
            if (step > 0) OutlinedButton(onClick = { step-- }, Modifier.height(52.dp)) { Text(texts(R.string.back)) }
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
            ) { Text(texts(if (step < STEPS - 1) R.string.next else R.string.start_game)) }
        }
    }
}

@Composable
private fun PlayersStep(preferences: Preferences, onPreferences: (Preferences) -> Unit) {
    val texts = LocalTexts.current
    val isClockwise = preferences.rules.direction == PlayDirection.CLOCKWISE
    Text(
        texts(if (isClockwise) R.string.players_hint_clockwise else R.string.players_hint_counterclockwise),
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
            label = { Text(texts(R.string.player_default, seat + 1)) },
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
    val texts = LocalTexts.current
    Section(texts(R.string.who_are_you)) {
        Choices(players.indices.toList() + null, me, { seat -> seat?.let(players::get) ?: texts(R.string.observer) }, onMe)
    }
    if (me == null) return
    val highlight = MaterialTheme.colorScheme.primary
    Section(texts(R.string.my_cards, hand.size, HAND_SIZE)) {
        Text(
            texts(R.string.my_cards_hint),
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
    val texts = LocalTexts.current
    val seats = players.indices.toList()
    Section(texts(R.string.who_called)) { Choices(seats, call.caller, players::get) { onChange(call.copy(caller = it)) } }
    Section(texts(R.string.called_rank)) {
        Choices(RANKS_AS_SHOWN, call.rank, { texts.rank(it).replaceFirstChar(Char::uppercase) }) { rank ->
            val canRaise = rank == Rank.TWO || !rules.raiseOnlyOnTwo
            onChange(call.copy(rank = rank, target = if (canRaise) call.target else DEFAULT_TARGET))
        }
    }
    if (call.rank == Rank.TWO || !rules.raiseOnlyOnTwo) {
        Section(texts(R.string.points_needed)) { Stepper(call.target, DEFAULT_TARGET..TOTAL_POINTS) { onChange(call.copy(target = it)) } }
    }
    Section(texts(R.string.suit)) {
        if (blind) {
            Text(
                texts(R.string.suit_after_blind),
                Modifier.padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.primary,
            )
        } else {
            SuitChoices(call.suit) { onChange(call.copy(suit = it)) }
        }
    }
    Section(texts(R.string.who_leads)) { Choices(seats, call.opener, players::get) { onChange(call.copy(opener = it)) } }
}

/** Only the app knows the answer: the other players are still judged as if they did not. */
@Composable
private fun CalledCardAnswer(question: CalledCardQuestion, calledCard: Card, ruledOut: Card?, onChange: (Card?) -> Unit) {
    val texts = LocalTexts.current
    val note = when (question) {
        CalledCardQuestion.NONE -> return
        CalledCardQuestion.ASK -> texts.exclusionNote(isCaller = false)
        CalledCardQuestion.ASK_CALLER -> texts.exclusionNote(isCaller = true)
        CalledCardQuestion.CONTRADICTED_BY_HAND ->
            texts(R.string.lack_contradicted_by_hand, texts.theCard(calledCard))
    }
    Section(texts(R.string.called_card)) {
        if (question != CalledCardQuestion.CONTRADICTED_BY_HAND) {
            Toggle(texts(R.string.i_lack, texts.theCard(calledCard)), ruledOut == calledCard) { onChange(calledCard.takeIf { _ -> it }) }
        }
        Text(
            note,
            Modifier.padding(bottom = 8.dp),
            color = if (question == CalledCardQuestion.CONTRADICTED_BY_HAND) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
