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
import io.github.dottorbooom.trovailsocio.engine.GameSetup
import io.github.dottorbooom.trovailsocio.engine.IllegalMoveException
import io.github.dottorbooom.trovailsocio.engine.PartnerEstimate
import io.github.dottorbooom.trovailsocio.engine.PartnerEstimator
import io.github.dottorbooom.trovailsocio.engine.Suit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The estimates of [game] after each of its plays; the last one is the current one. */
class Analysis(val game: Game, val timeline: List<PartnerEstimate>) {
    val current: PartnerEstimate get() = timeline.last()
}

class GameViewModel(application: Application) : AndroidViewModel(application) {
    private val store = GameStore(application)
    private var estimates = Job()
    private var timeline: EstimateTimeline

    var preferences by mutableStateOf(store.loadPreferences())
        private set

    /** The game in progress, or null while setting one up. */
    var game by mutableStateOf(store.loadGame())
        private set

    /** Lags behind [game] for as long as the calculation takes. */
    var analysis by mutableStateOf<Analysis?>(null)
        private set

    /** Something to tell the user, until it is dismissed. */
    var message by mutableStateOf<String?>(null)
        private set

    init {
        timeline = newTimeline()
        game?.let(::analyze)
    }

    fun updatePreferences(value: Preferences) {
        preferences = value
        store.savePreferences(value)
    }

    fun start(setup: GameSetup) {
        timeline = newTimeline()
        change { Game.start(setup) }
    }

    fun play(card: Card) = change { game?.play(card) }

    fun declareSuit(suit: Suit) = change { game?.declareSuit(suit) }

    fun correctPlayer(playIndex: Int, player: Int) = change { game?.correctPlayer(playIndex, player) }

    fun undo() = change { game?.undo() }

    fun abandonGame() {
        estimates.cancel()
        game = null
        analysis = null
        message = null
        store.saveGame(null)
    }

    fun dismissMessage() {
        message = null
    }

    private fun change(operation: () -> Game?) {
        val changed = try {
            operation() ?: return
        } catch (e: IllegalMoveException) {
            message = e.reason.message
            return
        }
        message = null
        game = changed
        store.saveGame(changed)
        analyze(changed)
    }

    private fun analyze(current: Game) {
        val timeline = timeline
        estimates.cancel()
        estimates = Job()
        viewModelScope.launch(estimates) {
            val start = SystemClock.elapsedRealtime()
            val result = withContext(Dispatchers.Default) { timeline.update(current) }
            Log.d("Estimate", "${current.plays.size} plays: ${SystemClock.elapsedRealtime() - start} ms")
            analysis = Analysis(current, result)
        }
    }

    private fun newTimeline() =
        EstimateTimeline(PartnerEstimator(EstimatorConfig.DEFAULT.copy(callerAlonePrior = preferences.callerAlonePrior)))
}
