package io.github.dottorbooom.trovailsocio

import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** The texts read from the resource files, since unit tests run without Android. */
class ResourceFileTexts(override val language: Language, folder: String, private val fallback: ResourceFileTexts? = null) : Texts {
    private val elements: List<Element> = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        .parse(File("src/main/res/$folder/strings.xml")).documentElement.childNodes
        .let { nodes -> List(nodes.length, nodes::item) }.filterIsInstance<Element>()

    val names: List<String> = elements.map { it.getAttribute("name") }

    /** The texts that are the same in every language, written once. */
    val untranslatable: Set<String> =
        elements.filter { it.getAttribute("translatable") == "false" }.map { it.getAttribute("name") }.toSet()

    val strings: Map<String, String> =
        elements.filter { it.tagName == "string" }.associate { it.getAttribute("name") to unescape(it.textContent) }

    val plurals: Map<String, Map<String, String>> = elements.filter { it.tagName == "plurals" }.associate { plural ->
        val items = plural.getElementsByTagName("item")
        plural.getAttribute("name") to
            List(items.length) { items.item(it) as Element }.associate { it.getAttribute("quantity") to unescape(it.textContent) }
    }

    override fun invoke(id: Int, vararg arguments: Any): String = format(string(STRING_NAMES.getValue(id)), arguments)

    override fun plural(id: Int, count: Int, vararg arguments: Any): String {
        val forms = plurals.getValue(PLURAL_NAMES.getValue(id))
        return format(forms.getValue(if (count == 1) "one" else "other"), arrayOf(count, *arguments))
    }

    private fun string(name: String): String = strings[name] ?: checkNotNull(fallback) { "Missing $name" }.string(name)

    private fun format(text: String, arguments: Array<out Any>) =
        if (arguments.isEmpty()) text else text.format(language.locale, *arguments)

    private fun unescape(text: String) = text.trim().replace(Regex("\\s+"), " ").replace("\\n", "\n").replace(Regex("\\\\(.)"), "$1")

    private companion object {
        val STRING_NAMES = names(R.string::class.java)
        val PLURAL_NAMES = names(R.plurals::class.java)

        fun names(type: Class<*>): Map<Int, String> = type.fields.associate { it.getInt(null) to it.name }
    }
}

val ENGLISH_TEXTS = ResourceFileTexts(Language.ENGLISH, "values")
val ITALIAN_TEXTS = ResourceFileTexts(Language.ITALIAN, "values-it", ENGLISH_TEXTS)
