package io.github.dottorbooom.trovailsocio

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import io.github.dottorbooom.trovailsocio.ui.ArchiveScreen
import io.github.dottorbooom.trovailsocio.ui.GameScreen
import io.github.dottorbooom.trovailsocio.ui.SetupScreen
import io.github.dottorbooom.trovailsocio.ui.TrovaIlSocioTheme

class MainActivity : ComponentActivity() {
    private val viewModel: GameViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        setContent {
            ProvideTexts(viewModel.preferences.language) {
                TrovaIlSocioTheme {
                    val game = viewModel.game
                    var showArchive by rememberSaveable { mutableStateOf(false) }
                    when {
                        game != null -> GameScreen(game, viewModel)
                        showArchive -> ArchiveScreen(viewModel) { showArchive = false }
                        else -> SetupScreen(viewModel.preferences, viewModel::updatePreferences, { showArchive = true }, viewModel::start)
                    }
                }
            }
        }
    }
}
