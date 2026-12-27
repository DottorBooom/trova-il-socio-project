package io.github.dottorbooom.trovailsocio

import android.app.Application
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.dottorbooom.trovailsocio.engine.Card
import io.github.dottorbooom.trovailsocio.engine.EstimateTimeline
import io.github.dottorbooom.trovailsocio.engine.EstimatorConfig
import io.github.dottorbooom.trovailsocio.engine.Game
import io.github.dottorbooom.trovailsocio.engine.GameRecord
import io.github.dottorbooom.trovailsocio.engine.GameSetup
import io.github.dottorbooom.trovailsocio.engine.IllegalMove
import io.github.dottorbooom.trovailsocio.engine.IllegalMoveException
import io.github.dottorbooom.trovailsocio.engine.PartnerEstimate
import io.github.dottorbooom.trovailsocio.engine.PartnerEstimator
import io.github.dottorbooom.trovailsocio.engine.Suit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A move that would give the user the called card, which they said they do not have. */
class Contradiction(val move: (GameRecord) -> GameRecord)

/** The estimates of [game] after each of its plays; the last one is the current one and took [millis]. */
class Analysis(val game: Game, val timeline: List<PartnerEstimate>, val millis: Double) {
    val current: PartnerEstimate get() = timeline.last()
}

class GameViewModel(application: Application) : AndroidViewModel(application) {
    private val store = GameStore(application)
    private var estimates = Job()
    private var timeline: EstimateTimeline

    var preferences by mutableStateOf(store.loadPreferences())
        private set

    private var record by mutableStateOf(store.loadGame())

    /** The game in progress, or null while setting one up. */
    val game: Game? get() = record?.game

    /** Lags behind [game] for as long as the calculation takes. */
    var analysis by mutableStateOf<Analysis?>(null)
        private set

    /** Something to tell the user, until it is dismissed. */
    var message by mutableStateOf<String?>(null)
        private set

    /** Waits for the user to take back their answer or the move. */
    var contradiction by mutableStateOf<Contradiction?>(null)
        private set

    init {
        timeline = newTimeline(record?.canonicalSeats ?: true)
        game?.let(::analyze)
    }

    fun updatePreferences(value: Preferences) {
        preferences = value
        store.savePreferences(value)
    }

    fun start(setup: GameSetup) {
        val started = GameRecord(Game.start(setup))
        timeline = newTimeline(started.canonicalSeats)
        show(started)
    }

    fun play(card: Card) = change { it.play(card) }

    fun declareSuit(suit: Suit) = change { it.declareSuit(suit) }

    fun correctPlayer(playIndex: Int, player: Int) = change { it.correctPlayer(playIndex, player) }

    fun undo() = change { it.undo() }

    /** The user had the called card after all: makes the move that was refused. */
    fun admitCalledCard(refused: Contradiction) = change { refused.move(it.admitCalledCard()) }

    fun dismissContradiction() {
        contradiction = null
    }

    fun abandonGame() {
        estimates.cancel()
        record = null
        analysis = null
        message = null
        contradiction = null
        store.saveGame(null)
    }

    fun dismissMessage() {
        message = null
    }

    private fun change(move: (GameRecord) -> GameRecord) {
        val changed = try {
            move(record ?: return)
        } catch (e: IllegalMoveException) {
            if (e.reason == IllegalMove.CALLED_CARD_RULED_OUT) contradiction = Contradiction(move) else message = e.reason.message
            return
        }
        show(changed)
    }

    private fun show(changed: GameRecord) {
        message = null
        record = changed
        store.saveGame(changed)
        analyze(changed.game)
    }

    private fun analyze(current: Game) {
        val timeline = timeline
        estimates.cancel()
        estimates = Job()
        viewModelScope.launch(estimates) {
            val start = SystemClock.elapsedRealtime()
            val result = withContext(Dispatchers.Default) { timeline.updateTimed(current) }
            Log.d("Estimate", "${current.plays.size} plays: ${SystemClock.elapsedRealtime() - start} ms")
            analysis = Analysis(current, result.map { it.estimate }, result.last().millis)
        }
    }

    private fun newTimeline(canonicalSeats: Boolean): EstimateTimeline {
        val config = EstimatorConfig.DEFAULT.copy(callerAlonePrior = preferences.callerAlonePrior)
        return EstimateTimeline(PartnerEstimator(config), canonicalSeats)
    }
}
