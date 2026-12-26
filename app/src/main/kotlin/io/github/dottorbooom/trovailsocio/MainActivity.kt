package io.github.dottorbooom.trovailsocio

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import io.github.dottorbooom.trovailsocio.ui.GameScreen
import io.github.dottorbooom.trovailsocio.ui.SetupScreen
import io.github.dottorbooom.trovailsocio.ui.TrovaIlSocioTheme

class MainActivity : ComponentActivity() {
    private val viewModel: GameViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        setContent {
            TrovaIlSocioTheme {
                val game = viewModel.game
                if (game == null) {
                    SetupScreen(viewModel.preferences, viewModel::updatePreferences, viewModel::start)
                } else {
                    GameScreen(game, viewModel)
                }
            }
        }
    }
}
