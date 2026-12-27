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
import io.github.dottorbooom.trovailsocio.engine.GameExport
import io.github.dottorbooom.trovailsocio.engine.GameRecord
import io.github.dottorbooom.trovailsocio.engine.GameSetup
import io.github.dottorbooom.trovailsocio.engine.IllegalMove
import io.github.dottorbooom.trovailsocio.engine.IllegalMoveException
import io.github.dottorbooom.trovailsocio.engine.PLAYER_COUNT
import io.github.dottorbooom.trovailsocio.engine.PartnerEstimate
import io.github.dottorbooom.trovailsocio.engine.PartnerEstimator
import io.github.dottorbooom.trovailsocio.engine.Suit
import io.github.dottorbooom.trovailsocio.engine.openingSeat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

/** A move that would give the user the called card, which they said they do not have. */
class Contradiction(val move: (GameRecord) -> GameRecord)

/** The estimates of [game] after each of its plays; the last one is the current one and took [millis]. */
class Analysis(val game: Game, val timeline: List<PartnerEstimate>, val millis: Double) {
    val current: PartnerEstimate get() = timeline.last()
}

class GameViewModel(application: Application) : AndroidViewModel(application) {
    private val store = GameStore(application)
    private val archive = GameArchive(File(application.filesDir, "games"))

    /** One at a time, in order. */
    private val storage = Dispatchers.IO.limitedParallelism(1)
    private var estimates = Job()
    private var config = EstimatorConfig.DEFAULT
    private var timeline: EstimateTimeline

    var preferences by mutableStateOf(store.loadPreferences())
        private set

    var record by mutableStateOf(store.loadGame())
        private set

    /** The game in progress, or null while setting one up. */
    val game: Game? get() = record?.game

    /** Lags behind [game] for as long as the calculation takes. */
    var analysis by mutableStateOf<Analysis?>(null)
        private set

    /** The games of the archive, the latest first; null until they are loaded. */
    var archivedGames by mutableStateOf<List<ArchivedGame>?>(null)
        private set

    /** Whether the user already answered, or skipped, the question that follows a blind trick. */
    private var skippedExclusion by mutableStateOf(false)

    val asksExclusion: Boolean get() = !skippedExclusion && record?.canAskExclusion == true

    /** Why the last move was refused, until the user is told. */
    var refusal by mutableStateOf<IllegalMove?>(null)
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

    fun start(setup: GameSetup, isTest: Boolean) {
        val started = GameRecord(
            Game.start(setup),
            isTest = isTest,
            id = UUID.randomUUID().toString(),
            startedAtEpochSec = System.currentTimeMillis() / 1000,
        )
        timeline = newTimeline(started.canonicalSeats)
        show(started)
    }

    fun play(card: Card) = change { it.play(card) }

    fun declareSuit(suit: Suit) {
        skippedExclusion = false
        change { it.declareSuit(suit) }
    }

    /** The answer to [asksExclusion]. */
    fun answerExclusion(isExcluded: Boolean) {
        skippedExclusion = true
        if (isExcluded) change { it.excludeCalledCard() }
    }

    fun correctPlayer(playIndex: Int, player: Int) = change { it.correctPlayer(playIndex, player) }

    fun undo() = change { it.undo() }

    /** The user had the called card after all: makes the move that was refused. */
    fun admitCalledCard(refused: Contradiction) = change { refused.move(it.admitCalledCard()) }

    fun dismissContradiction() {
        contradiction = null
    }

    /**
     * Ends the game in progress, whatever its state. It goes to the archive if at least one trick was
     * completed. [declaredHolder] is who had the called card according to the user, if it was not played.
     */
    fun closeGame(declaredHolder: Int? = null) {
        val closed = record ?: return
        val timeline = timeline
        val config = config
        estimates.cancel()
        record = null
        analysis = null
        refusal = null
        contradiction = null
        if (closed.game.completedTricks.isEmpty()) return store.saveGame(null)
        // Loaded again from scratch, or the list would stay where it was, with the new game out of sight above.
        archivedGames = null
        viewModelScope.launch {
            // Even if the user leaves the app right now. Until this ends, the game is still saved as in progress.
            withContext(NonCancellable) {
                val isSaved = withContext(storage) { archive(closed, timeline, config, declaredHolder) }
                if (isSaved && record == null) store.saveGame(null)
            }
        }
    }

    private fun archive(closed: GameRecord, timeline: EstimateTimeline, config: EstimatorConfig, declaredHolder: Int?): Boolean {
        val identified = if (closed.id == null) closed.copy(id = UUID.randomUUID().toString()) else closed
        val export = GameExport.of(
            identified, timeline.updateTimed(closed.game), config, SEED, BuildConfig.VERSION_NAME, BuildConfig.ENGINE_COMMIT,
            declaredHolder, endedAtEpochSec = System.currentTimeMillis() / 1000,
        )
        val opening = closed.game.openingSeat
        val names = List(PLAYER_COUNT) { closed.game.setup.players[(it + opening) % PLAYER_COUNT] }
        return try {
            archive.add(names, export)
            true
        } catch (e: IOException) {
            Log.e("GameViewModel", "Cannot archive the game", e)
            false
        }
    }

    fun loadArchive() = changeArchive { }

    fun updateArchived(game: ArchivedGame) = changeArchive { update(game) }

    fun deleteArchived(game: ArchivedGame) = changeArchive { delete(game) }

    fun deleteArchive() = changeArchive { deleteAll() }

    private fun changeArchive(change: GameArchive.() -> Unit) {
        viewModelScope.launch {
            archivedGames = withContext(storage) {
                try {
                    archive.change()
                } catch (e: IOException) {
                    Log.e("GameViewModel", "Cannot change the archive", e)
                }
                archive.load()
            }
        }
    }

    fun dismissRefusal() {
        refusal = null
    }

    private fun change(move: (GameRecord) -> GameRecord) {
        val changed = try {
            move(record ?: return)
        } catch (e: IllegalMoveException) {
            if (e.reason == IllegalMove.CALLED_CARD_RULED_OUT) contradiction = Contradiction(move) else refusal = e.reason
            return
        }
        show(changed)
    }

    private fun show(changed: GameRecord) {
        refusal = null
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
            val computed = withContext(Dispatchers.Default) { timeline.updateTimed(current) }
            Log.d("Estimate", "${current.plays.size} plays: ${SystemClock.elapsedRealtime() - start} ms")
            val estimated = record?.takeIf { it.game == current } ?: return@launch
            val result = estimated.withFirstTimes(computed)
            record = estimated.copy(millis = result.map { it.millis }).also(store::saveGame)
            analysis = Analysis(current, result.map { it.estimate }, result.last().millis)
        }
    }

    private fun newTimeline(canonicalSeats: Boolean): EstimateTimeline {
        config = EstimatorConfig.DEFAULT.copy(callerAlonePrior = preferences.callerAlonePrior)
        return EstimateTimeline(PartnerEstimator(config, SEED), canonicalSeats)
    }

    private companion object {
        const val SEED = 0L
    }
}
