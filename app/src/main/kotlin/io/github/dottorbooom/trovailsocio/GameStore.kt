package io.github.dottorbooom.trovailsocio

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import androidx.core.content.edit
import io.github.dottorbooom.trovailsocio.engine.BlindFirstTrick
import io.github.dottorbooom.trovailsocio.engine.EstimatorConfig
import io.github.dottorbooom.trovailsocio.engine.GameCodec
import io.github.dottorbooom.trovailsocio.engine.GameRecord
import io.github.dottorbooom.trovailsocio.engine.GameRules
import io.github.dottorbooom.trovailsocio.engine.PLAYER_COUNT
import io.github.dottorbooom.trovailsocio.engine.PlayDirection
import java.io.File
import java.io.IOException

/** What is remembered from one game to the next. */
data class Preferences(
    val players: List<String> = List(PLAYER_COUNT) { "" },
    val me: Int? = 0,
    val rules: GameRules = GameRules(),
    val callerAlonePrior: Double = EstimatorConfig.DEFAULT.callerAlonePrior,
    val language: LanguageChoice = LanguageChoice.SYSTEM,
)

/** Keeps the game in progress and the preferences in the private storage of the app. */
class GameStore(context: Context) {
    private val gameFile = AtomicFile(File(context.filesDir, "game.properties"))
    private val settings = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun loadGame(): GameRecord? {
        val text = try {
            gameFile.readFully().decodeToString()
        } catch (_: IOException) {
            return null
        }
        return try {
            GameCodec.decodeRecord(text)
        } catch (e: IllegalArgumentException) {
            Log.w("GameStore", "Discarding an unreadable saved game", e)
            null
        }
    }

    fun saveGame(record: GameRecord?) {
        if (record == null) {
            gameFile.delete()
            return
        }
        val stream = gameFile.startWrite()
        try {
            stream.write(GameCodec.encodeRecord(record).encodeToByteArray())
            gameFile.finishWrite(stream)
        } catch (e: IOException) {
            gameFile.failWrite(stream)
            Log.e("GameStore", "Cannot save the game", e)
        }
    }

    fun loadPreferences(): Preferences {
        val defaults = Preferences()
        val rules = defaults.rules
        return Preferences(
            players = List(PLAYER_COUNT) { settings.getString("player.$it", null) ?: defaults.players[it] },
            me = settings.getInt("me", defaults.me ?: OBSERVER).takeIf { it in 0 until PLAYER_COUNT },
            rules = GameRules(
                direction = enumOr(settings.getString("direction", null), rules.direction, PlayDirection.entries),
                blindFirstTrick = enumOr(settings.getString("blind", null), rules.blindFirstTrick, BlindFirstTrick.entries),
                blindMinTarget = settings.getInt("blindMinTarget", rules.blindMinTarget),
                trumpCountsInBlindTrick = settings.getBoolean("trumpInBlind", rules.trumpCountsInBlindTrick),
                raiseOnlyOnTwo = settings.getBoolean("raiseOnlyOnTwo", rules.raiseOnlyOnTwo),
            ),
            callerAlonePrior = settings.getFloat("alonePrior", defaults.callerAlonePrior.toFloat()).toDouble(),
            language = enumOr(settings.getString("language", null), defaults.language, LanguageChoice.entries),
        )
    }

    fun savePreferences(preferences: Preferences) = settings.edit {
        preferences.players.forEachIndexed { seat, name -> putString("player.$seat", name) }
        putInt("me", preferences.me ?: OBSERVER)
        putString("direction", preferences.rules.direction.name)
        putString("blind", preferences.rules.blindFirstTrick.name)
        putInt("blindMinTarget", preferences.rules.blindMinTarget)
        putBoolean("trumpInBlind", preferences.rules.trumpCountsInBlindTrick)
        putBoolean("raiseOnlyOnTwo", preferences.rules.raiseOnlyOnTwo)
        putFloat("alonePrior", preferences.callerAlonePrior.toFloat())
        putString("language", preferences.language.name)
    }

    private fun <T : Enum<T>> enumOr(name: String?, default: T, all: List<T>): T = all.find { it.name == name } ?: default

    private companion object {
        const val OBSERVER = -1
    }
}
