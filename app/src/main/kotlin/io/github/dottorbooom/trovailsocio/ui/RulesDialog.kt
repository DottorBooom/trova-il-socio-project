package io.github.dottorbooom.trovailsocio.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.dottorbooom.trovailsocio.Preferences
import io.github.dottorbooom.trovailsocio.engine.BlindFirstTrick
import io.github.dottorbooom.trovailsocio.engine.DEFAULT_TARGET
import io.github.dottorbooom.trovailsocio.engine.PlayDirection
import io.github.dottorbooom.trovailsocio.engine.TOTAL_POINTS
import io.github.dottorbooom.trovailsocio.label
import kotlin.math.roundToInt

@Composable
fun RulesDialog(preferences: Preferences, onChange: (Preferences) -> Unit, onDismiss: () -> Unit) {
    val rules = preferences.rules
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fatto") } },
        title = { Text("Regole del tavolo") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Section("Senso di gioco") {
                    Choices(PlayDirection.entries, rules.direction, { it.label }) {
                        onChange(preferences.copy(rules = rules.copy(direction = it)))
                    }
                }
                Toggle("Oltre 61 solo se si chiama il 2", rules.raiseOnlyOnTwo) {
                    onChange(preferences.copy(rules = rules.copy(raiseOnlyOnTwo = it)))
                }
                Section("Prima presa al buio") {
                    Choices(BlindFirstTrick.entries, rules.blindFirstTrick, { it.label }) {
                        onChange(preferences.copy(rules = rules.copy(blindFirstTrick = it)))
                    }
                }
                if (rules.blindFirstTrick == BlindFirstTrick.HIGH_BID_ON_TWO) {
                    Text("Con il 2, a partire da questi punti:", style = MaterialTheme.typography.bodyMedium)
                    Stepper(rules.blindMinTarget, DEFAULT_TARGET..TOTAL_POINTS) {
                        onChange(preferences.copy(rules = rules.copy(blindMinTarget = it)))
                    }
                }
                if (rules.blindFirstTrick != BlindFirstTrick.NEVER) {
                    Toggle("La briscola vale anche nella presa al buio", rules.trumpCountsInBlindTrick) {
                        onChange(preferences.copy(rules = rules.copy(trumpCountsInBlindTrick = it)))
                    }
                }
                Section("Quanto spesso il chiamante si chiama da solo (%)") {
                    Stepper((preferences.callerAlonePrior * 100).roundToInt(), 1..50) {
                        onChange(preferences.copy(callerAlonePrior = it / 100.0))
                    }
                }
            }
        },
    )
}
