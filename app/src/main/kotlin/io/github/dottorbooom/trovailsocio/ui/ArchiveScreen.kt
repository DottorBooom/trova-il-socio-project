package io.github.dottorbooom.trovailsocio.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import io.github.dottorbooom.trovailsocio.ArchivedGame
import io.github.dottorbooom.trovailsocio.GameArchive
import io.github.dottorbooom.trovailsocio.GameViewModel
import io.github.dottorbooom.trovailsocio.LocalTexts
import io.github.dottorbooom.trovailsocio.R
import io.github.dottorbooom.trovailsocio.call
import io.github.dottorbooom.trovailsocio.date
import io.github.dottorbooom.trovailsocio.engine.GameExportCodec
import io.github.dottorbooom.trovailsocio.engine.OutcomeSource
import io.github.dottorbooom.trovailsocio.engine.partnerKnowledge
import io.github.dottorbooom.trovailsocio.fileName
import io.github.dottorbooom.trovailsocio.holder
import io.github.dottorbooom.trovailsocio.notes
import io.github.dottorbooom.trovailsocio.outcome
import io.github.dottorbooom.trovailsocio.writeZip
import java.io.File
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A file to hand over: one game as JSON, or several in a zip. */
private class ExportFile(val name: String, val type: String, val write: (OutputStream) -> Unit)

private fun exportFile(game: ArchivedGame) = ExportFile(game.export.fileName, "application/json") { output ->
    output.use { it.write(GameExportCodec.encode(game.export).encodeToByteArray()) }
}

private fun exportFile(games: List<ArchivedGame>) =
    ExportFile("trova-il-socio-archivio.zip", "application/zip") { output -> writeZip(games.map { it.export }, output) }

@Composable
fun ArchiveScreen(viewModel: GameViewModel, onClose: () -> Unit) {
    val texts = LocalTexts.current
    var openGame by rememberSaveable { mutableStateOf<String?>(null) }
    var askDeleteAll by rememberSaveable { mutableStateOf(false) }
    val games = viewModel.archivedGames
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf<ExportFile?>(null) }

    fun tell(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    fun saveTo(uri: android.net.Uri?) {
        val file = saving
        saving = null
        if (uri == null) return
        // The app was closed meanwhile: the file exists, but there is nothing to put in it.
        if (file == null) return tell(texts(R.string.save_interrupted))
        scope.launch {
            val isSaved = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openOutputStream(uri, "wt")?.let(file.write) != null
                } catch (_: IOException) {
                    false
                }
            }
            tell(texts(if (isSaved) R.string.saved else R.string.save_failed))
        }
    }
    val saveJson = rememberLauncherForActivityResult(CreateDocument("application/json"), ::saveTo)
    val saveZip = rememberLauncherForActivityResult(CreateDocument("application/zip"), ::saveTo)

    fun save(file: ExportFile) {
        saving = file
        try {
            (if (file.type == "application/json") saveJson else saveZip).launch(file.name)
        } catch (_: ActivityNotFoundException) {
            tell(texts(R.string.no_app_to_save))
        }
    }

    fun share(file: ExportFile) {
        scope.launch {
            try {
                context.startActivity(shareIntent(context, file))
            } catch (_: IOException) {
                tell(texts(R.string.share_failed))
            }
        }
    }

    BackHandler(onBack = onClose)
    LaunchedEffect(Unit) { viewModel.loadArchive() }
    if (askDeleteAll) {
        ConfirmDialog(
            texts(R.string.delete_all), texts(R.string.delete_all_text), texts(R.string.delete_all),
            onConfirm = viewModel::deleteArchive, onDismiss = { askDeleteAll = false },
        )
    }
    games?.find { it.fileName == openGame }?.let { game ->
        GameDialog(
            game,
            onUpdate = viewModel::updateArchived,
            onShare = { share(exportFile(game)) },
            onSave = { save(exportFile(game)) },
            onDelete = { viewModel.deleteArchived(game) },
            onDismiss = { openGame = null },
        )
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp)) {
        TopBar(texts(R.string.archive), Modifier.padding(top = 8.dp)) {
            TextButton(onClick = onClose) { Text(texts(R.string.close)) }
            LanguageButton(viewModel.preferences.language) { viewModel.updatePreferences(viewModel.preferences.copy(language = it)) }
        }
        val hint = when {
            games == null -> texts(R.string.archive_loading)
            games.isEmpty() -> texts(R.string.archive_empty)
            else -> texts.plural(R.plurals.archive_count, games.size, GameArchive.MAX_GAMES)
        }
        Text(hint, Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        if (games.isNullOrEmpty()) return@Column
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { share(exportFile(games)) }) { Text(texts(R.string.share_all)) }
            OutlinedButton(onClick = { save(exportFile(games)) }) { Text(texts(R.string.save_all)) }
        }
        TextButton(onClick = { askDeleteAll = true }) { Text(texts(R.string.delete_all), color = MaterialTheme.colorScheme.error) }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(games, key = { it.fileName }) { game ->
                Card(Modifier.fillMaxWidth().clickable { openGame = game.fileName }) {
                    Column(Modifier.padding(12.dp)) {
                        Text(texts.call(game), fontWeight = FontWeight.SemiBold)
                        Text(texts.outcome(game))
                        Text(
                            (listOf(texts.date(game)) + texts.notes(game)).joinToString(" · "),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GameDialog(
    game: ArchivedGame,
    onUpdate: (ArchivedGame) -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val texts = LocalTexts.current
    var askDelete by remember { mutableStateOf(false) }
    if (askDelete) {
        return ConfirmDialog(
            texts(R.string.delete_game), texts(R.string.delete_game_text), texts(R.string.delete),
            onConfirm = {
                onDismiss()
                onDelete()
            },
            onDismiss = { askDelete = false },
        )
    }
    val export = game.export
    val caller = export.game.setup.caller
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(texts.call(game)) },
        text = {
            Column {
                Text((listOf(texts.date(game)) + texts.notes(game)).joinToString(" · "), color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (export.source == OutcomeSource.CALLED_CARD_PLAYED) {
                    Text(texts.outcome(game), Modifier.padding(top = 12.dp))
                } else {
                    Section(texts(R.string.who_was_partner)) {
                        Choices(
                            export.game.partnerKnowledge.possibleHolders.toList() + null,
                            export.holder,
                            { seat -> seat?.let { texts.holder(game.names, caller, it) } ?: texts(R.string.unknown) },
                        ) { onUpdate(game.copy(export = export.declareHolder(it))) }
                    }
                }
                Toggle(texts(R.string.trial_game), export.record.isTest) {
                    onUpdate(game.copy(export = export.copy(record = export.record.copy(isTest = it))))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onShare) { Text(texts(R.string.share)) }
                    OutlinedButton(onClick = onSave) { Text(texts(R.string.save)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(texts(R.string.close)) } },
        dismissButton = { TextButton(onClick = { askDelete = true }) { Text(texts(R.string.delete), color = MaterialTheme.colorScheme.error) } },
    )
}

/** Lets the user pick an app, which can then read this one file. */
private suspend fun shareIntent(context: Context, file: ExportFile): Intent = withContext(Dispatchers.IO) {
    val directory = File(context.cacheDir, "exports")
    directory.deleteRecursively()
    directory.mkdirs()
    val copy = File(directory, file.name)
    file.write(copy.outputStream())
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", copy)
    val send = Intent(Intent.ACTION_SEND).setType(file.type).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // Also gives the system dialog permission to read the file, for its preview.
    send.clipData = ClipData.newRawUri(file.name, uri)
    Intent.createChooser(send, null)
}
