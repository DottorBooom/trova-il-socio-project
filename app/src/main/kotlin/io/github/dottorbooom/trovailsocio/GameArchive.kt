package io.github.dottorbooom.trovailsocio

import io.github.dottorbooom.trovailsocio.engine.GameExport
import io.github.dottorbooom.trovailsocio.engine.GameExportCodec
import io.github.dottorbooom.trovailsocio.engine.PLAYER_COUNT
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.Locale
import java.util.Properties
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** A game that is over. The [names], by seat of the exported game, never leave the phone. */
data class ArchivedGame(val fileName: String, val names: List<String>, val export: GameExport)

/**
 * The games played, one file each, in the private storage of the app. When there are more than
 * [limit], the oldest ones are deleted.
 */
class GameArchive(private val directory: File, private val limit: Int = MAX_GAMES) {

    /** The latest first. Files that cannot be read are left out. */
    fun load(): List<ArchivedGame> = files().asReversed().mapNotNull(::read)

    fun add(names: List<String>, export: GameExport): ArchivedGame {
        val id = checkNotNull(export.record.id)
        // The file names sort by date. The same game may already be here, if the app was stopped while closing it.
        files().filter { it.name.endsWith("-$id$EXTENSION") }.forEach(File::delete)
        val game = ArchivedGame("%012d-%s%s".format(Locale.ROOT, export.endedAtEpochSec ?: 0, id, EXTENSION), names, export)
        write(game)
        files().filter { it.name != game.fileName }.dropLast(limit - 1).forEach(File::delete)
        return game
    }

    /** Replaces the game with the same file name. */
    fun update(game: ArchivedGame) = write(game)

    fun delete(game: ArchivedGame) {
        File(directory, game.fileName).delete()
    }

    fun deleteAll() = files().forEach(File::delete)

    private fun files(): List<File> = directory.listFiles().orEmpty().filter { it.name.endsWith(EXTENSION) }.sortedBy { it.name }

    private fun read(file: File): ArchivedGame? = try {
        val properties = file.reader().use { Properties().apply { load(it) } }
        fun text(key: String) = requireNotNull(properties.getProperty(key)) { "Missing $key" }
        ArchivedGame(file.name, List(PLAYER_COUNT) { text("name.$it") }, GameExportCodec.decode(text("export")))
    } catch (_: IOException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun write(game: ArchivedGame) {
        val properties = Properties()
        game.names.forEachIndexed { seat, name -> properties["name.$seat"] = name }
        properties["export"] = GameExportCodec.encode(game.export)
        directory.mkdirs()
        // Written aside first: a game is never left half written.
        val temporary = File(directory, "${game.fileName}.tmp")
        temporary.writer().use { properties.store(it, null) }
        if (!temporary.renameTo(File(directory, game.fileName))) throw IOException("Cannot write ${game.fileName}")
    }

    companion object {
        const val MAX_GAMES = 200
        private const val EXTENSION = ".game"
    }
}

/** What to call an exported game, without telling who played. */
val GameExport.fileName: String get() = "partita-${record.id.orEmpty().take(8)}.json"

/** Writes the games to one file that the replay tool can read. */
fun writeZip(games: List<GameExport>, output: OutputStream) = ZipOutputStream(output).use { zip ->
    games.forEachIndexed { index, export ->
        zip.putNextEntry(ZipEntry("%03d-%s".format(Locale.ROOT, index + 1, export.fileName)))
        zip.write(GameExportCodec.encode(export).encodeToByteArray())
        zip.closeEntry()
    }
}
