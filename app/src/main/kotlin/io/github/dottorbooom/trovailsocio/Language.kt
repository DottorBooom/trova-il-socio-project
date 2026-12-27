package io.github.dottorbooom.trovailsocio

import java.util.Locale

/** A language the app speaks. The [locale] also decides how numbers and dates are written. */
enum class Language(val locale: Locale) {
    ITALIAN(Locale.ITALY),
    ENGLISH(Locale.US),
}

/** What the user chose: to follow the phone, or always the same [language]. */
enum class LanguageChoice(private val language: Language?) {
    SYSTEM(null),
    ITALIAN(Language.ITALIAN),
    ENGLISH(Language.ENGLISH),
    ;

    /** On phones in any other language the app speaks English. */
    fun resolve(phone: Locale): Language =
        language ?: if (phone.language == Language.ITALIAN.locale.language) Language.ITALIAN else Language.ENGLISH
}
