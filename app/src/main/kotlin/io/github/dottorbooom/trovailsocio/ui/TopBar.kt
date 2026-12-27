package io.github.dottorbooom.trovailsocio.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import io.github.dottorbooom.trovailsocio.LanguageChoice
import io.github.dottorbooom.trovailsocio.LocalTexts
import io.github.dottorbooom.trovailsocio.R
import kotlin.math.max

/** The title with the [actions] on its right or, on narrow screens or with large fonts, above it. Neither is ever cut. */
@Composable
fun TopBar(title: String, modifier: Modifier = Modifier, actions: @Composable () -> Unit) {
    Layout(
        content = {
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) { actions() }
        },
        modifier = modifier.fillMaxWidth(),
    ) { (titleText, buttons), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val right = buttons.measure(loose)
        val fits = titleText.maxIntrinsicWidth(constraints.maxHeight) + right.width <= constraints.maxWidth
        val left = titleText.measure(loose)
        val height = if (fits) max(left.height, right.height) else left.height + right.height
        layout(constraints.maxWidth, height) {
            right.place(constraints.maxWidth - right.width, if (fits) (height - right.height) / 2 else 0)
            left.place(0, if (fits) (height - left.height) / 2 else right.height)
        }
    }
}

/** A globe that opens the choice of the language. It takes 48 dp, whatever the language and the font size. */
@Composable
fun LanguageButton(choice: LanguageChoice, onChoose: (LanguageChoice) -> Unit) {
    val texts = LocalTexts.current
    var isOpen by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { isOpen = true }) {
            Icon(painterResource(R.drawable.ic_language), texts(R.string.language), tint = MaterialTheme.colorScheme.primary)
        }
        DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            for (option in LanguageChoice.entries) {
                val name = when (option) {
                    LanguageChoice.SYSTEM -> R.string.language_system
                    LanguageChoice.ITALIAN -> R.string.language_italian
                    LanguageChoice.ENGLISH -> R.string.language_english
                }
                fun choose() {
                    isOpen = false
                    onChoose(option)
                }
                DropdownMenuItem(
                    text = { Text(texts(name)) },
                    onClick = ::choose,
                    modifier = Modifier.selectable(option == choice, role = Role.RadioButton, onClick = ::choose),
                    trailingIcon = { if (option == choice) Text("✓", color = MaterialTheme.colorScheme.primary) },
                )
            }
        }
    }
}
