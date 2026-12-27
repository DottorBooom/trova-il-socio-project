package io.github.dottorbooom.trovailsocio.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.dottorbooom.trovailsocio.Language
import io.github.dottorbooom.trovailsocio.LocalTexts
import io.github.dottorbooom.trovailsocio.Preferences
import io.github.dottorbooom.trovailsocio.R
import io.github.dottorbooom.trovailsocio.blindFirstTrick
import io.github.dottorbooom.trovailsocio.direction
import io.github.dottorbooom.trovailsocio.engine.BlindFirstTrick
import io.github.dottorbooom.trovailsocio.engine.DEFAULT_TARGET
import io.github.dottorbooom.trovailsocio.engine.PlayDirection
import io.github.dottorbooom.trovailsocio.engine.TOTAL_POINTS
import kotlin.math.roundToInt

@Composable
fun RulesDialog(preferences: Preferences, onChange: (Preferences) -> Unit, onDismiss: () -> Unit) {
    val texts = LocalTexts.current
    val rules = preferences.rules
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(texts(R.string.done)) } },
        title = { Text(texts(R.string.rules_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Section(texts(R.string.direction)) {
                    Choices(PlayDirection.entries, rules.direction, texts::direction) {
                        onChange(preferences.copy(rules = rules.copy(direction = it)))
                    }
                }
                Toggle(texts(R.string.raise_only_on_two), rules.raiseOnlyOnTwo) {
                    onChange(preferences.copy(rules = rules.copy(raiseOnlyOnTwo = it)))
                }
                Section(texts(R.string.blind_first_trick)) {
                    Choices(BlindFirstTrick.entries, rules.blindFirstTrick, texts::blindFirstTrick) {
                        onChange(preferences.copy(rules = rules.copy(blindFirstTrick = it)))
                    }
                }
                if (rules.blindFirstTrick == BlindFirstTrick.HIGH_BID_ON_TWO) {
                    Text(texts(R.string.blind_from), style = MaterialTheme.typography.bodyMedium)
                    Stepper(rules.blindMinTarget, DEFAULT_TARGET..TOTAL_POINTS) {
                        onChange(preferences.copy(rules = rules.copy(blindMinTarget = it)))
                    }
                }
                if (rules.blindFirstTrick != BlindFirstTrick.NEVER) {
                    Toggle(texts(R.string.trump_in_blind), rules.trumpCountsInBlindTrick) {
                        onChange(preferences.copy(rules = rules.copy(trumpCountsInBlindTrick = it)))
                    }
                }
                Section(texts(R.string.alone_prior)) {
                    Stepper((preferences.callerAlonePrior * 100).roundToInt(), 1..50) {
                        onChange(preferences.copy(callerAlonePrior = it / 100.0))
                    }
                }
                // The Italian names already say what the cards are called.
                if (texts.language == Language.ENGLISH) {
                    Section(texts(R.string.legend_title)) {
                        Text(texts(R.string.legend_suits), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium)
                        Text(texts(R.string.legend_ranks), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
    )
}
