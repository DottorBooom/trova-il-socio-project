package io.github.dottorbooom.trovailsocio

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext

/** The string resources in the language in use, which may not be the one of the phone. */
interface Texts {
    val language: Language

    operator fun invoke(@StringRes id: Int, vararg arguments: Any): String

    /** The [count] is also the first argument of the text. */
    fun plural(@PluralsRes id: Int, count: Int, vararg arguments: Any): String
}

private class ResourceTexts(override val language: Language, private val resources: Resources) : Texts {
    override fun invoke(id: Int, vararg arguments: Any): String =
        if (arguments.isEmpty()) resources.getString(id) else resources.getString(id, *arguments)

    override fun plural(id: Int, count: Int, vararg arguments: Any): String = resources.getQuantityString(id, count, count, *arguments)
}

/**
 * The texts for the current screen. Dialogs and menus have a context of their own, with the language
 * of the phone: unlike stringResource, this gives them the language of the app too.
 */
val LocalTexts = staticCompositionLocalOf<Texts> { error("No language was provided") }

/** Shows the [content] in the language chosen. Changing it only redraws the screen. */
@Composable
fun ProvideTexts(choice: LanguageChoice, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val texts = remember(context, configuration, choice) { textsOf(context, configuration, choice) }
    CompositionLocalProvider(LocalTexts provides texts, content = content)
}

private fun textsOf(context: Context, configuration: Configuration, choice: LanguageChoice): Texts {
    // Not the locale of [configuration]: Android puts there the first language of the phone that the app has.
    val language = choice.resolve(Resources.getSystem().configuration.locales[0])
    val localized = Configuration(configuration).apply { setLocale(language.locale) }
    return ResourceTexts(language, context.createConfigurationContext(localized).resources)
}
