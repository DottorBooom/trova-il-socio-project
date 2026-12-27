package io.github.dottorbooom.trovailsocio

import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class LanguageTest {
    private fun LanguageChoice.on(phone: String) = resolve(Locale.forLanguageTag(phone))

    @Test
    fun `by default the app follows the phone, in English unless it is Italian`() {
        assertEquals(LanguageChoice.SYSTEM, Preferences().language)
        for (phone in listOf("it-IT", "it-CH", "it")) assertEquals(Language.ITALIAN, LanguageChoice.SYSTEM.on(phone), phone)
        for (phone in listOf("en-US", "en-GB", "fr-FR", "de-IT", "ar-EG")) assertEquals(Language.ENGLISH, LanguageChoice.SYSTEM.on(phone), phone)
    }

    @Test
    fun `a language chosen by hand wins over the phone`() {
        for (phone in listOf("it-IT", "en-US", "fr-FR")) {
            assertEquals(Language.ITALIAN, LanguageChoice.ITALIAN.on(phone))
            assertEquals(Language.ENGLISH, LanguageChoice.ENGLISH.on(phone))
        }
    }
}
