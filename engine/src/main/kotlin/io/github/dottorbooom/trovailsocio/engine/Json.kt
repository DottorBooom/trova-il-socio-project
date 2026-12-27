package io.github.dottorbooom.trovailsocio.engine

/**
 * Just enough JSON for the exported games: maps, lists, strings, booleans, null and numbers. When
 * read, numbers are kept as [JsonNumber], so that no digit is lost.
 */
internal data class JsonNumber(val text: String)

internal class JsonException(message: String) : IllegalArgumentException(message)

/** Objects go on several lines, down to the given number of [levels]; what is deeper stays on one. */
internal fun writeJson(value: Any?, levels: Int = 2): String = buildString { writeValue(value, levels, "\n") }

private fun StringBuilder.writeValue(value: Any?, levels: Int, newLine: String) {
    when (value) {
        null, is Boolean, is Int, is Long -> append(value)
        is Double -> {
            require(value.isFinite()) { "JSON has no $value" }
            append(value)
        }
        is JsonNumber -> append(value.text)
        is String -> writeText(value)
        is Map<*, *> -> writeAll('{', '}', value.entries, levels, newLine) { (key, item), inner ->
            writeText(key as String)
            append(": ")
            writeValue(item, levels - 1, inner)
        }
        is List<*> -> writeAll('[', ']', value, levels, newLine) { item, inner -> writeValue(item, levels - 1, inner) }
        else -> throw IllegalArgumentException("Not a JSON value: $value")
    }
}

private fun <T> StringBuilder.writeAll(
    open: Char, close: Char, items: Collection<T>, levels: Int, newLine: String, write: (T, String) -> Unit,
) {
    val inner = if (levels > 0) "$newLine  " else newLine
    append(open)
    items.forEachIndexed { index, item ->
        if (index > 0) append(if (levels > 0) "," else ", ")
        if (levels > 0) append(inner)
        write(item, inner)
    }
    if (levels > 0 && items.isNotEmpty()) append(newLine)
    append(close)
}

private fun StringBuilder.writeText(text: String) {
    append('"')
    for (char in text) {
        when {
            char == '"' || char == '\\' -> append('\\').append(char)
            char < ' ' -> append("\\u").append(char.code.toString(16).padStart(4, '0'))
            else -> append(char)
        }
    }
    append('"')
}

/** Throws a [JsonException] if [text] is not one complete JSON value. */
internal fun readJson(text: String): Any? = JsonReader(text).read()

private class JsonReader(private val text: String) {
    private var position = 0

    fun read(): Any? {
        val value = value(0)
        skipSpaces()
        if (position < text.length) fail("Unexpected text after the end")
        return value
    }

    private fun fail(problem: String): Nothing = throw JsonException("$problem, at character $position")

    private fun skipSpaces() {
        while (position < text.length && text[position] in " \t\r\n") position++
    }

    private fun peek(): Char {
        skipSpaces()
        return text.getOrNull(position) ?: fail("The text ends too early")
    }

    private fun take(expected: Char) {
        if (peek() != expected) fail("Expected '$expected'")
        position++
    }

    private fun value(depth: Int): Any? {
        if (depth > MAX_DEPTH) fail("Too many levels")
        return when (peek()) {
            '{' -> {
                val members = linkedMapOf<String, Any?>()
                items('{', '}') {
                    val key = string()
                    take(':')
                    if (key in members) fail("\"$key\" is repeated")
                    members[key] = value(depth + 1)
                }
                members
            }
            '[' -> mutableListOf<Any?>().also { list -> items('[', ']') { list += value(depth + 1) } }
            '"' -> string()
            else -> word()
        }
    }

    private fun items(open: Char, close: Char, item: () -> Unit) {
        take(open)
        if (peek() == close) {
            position++
            return
        }
        while (true) {
            item()
            if (peek() == close) break
            take(',')
        }
        position++
    }

    private fun word(): Any? {
        val start = position
        while (position < text.length && text[position] !in " \t\r\n,:{}[]\"") position++
        return when (val word = text.substring(start, position)) {
            "true" -> true
            "false" -> false
            "null" -> null
            else -> if (NUMBER.matches(word)) JsonNumber(word) else fail("Unexpected \"$word\"")
        }
    }

    private fun string(): String {
        take('"')
        val result = StringBuilder()
        while (true) {
            when (val char = text.getOrNull(position++) ?: fail("The text ends too early")) {
                '"' -> return result.toString()
                '\\' -> result.append(escaped())
                else -> if (char < ' ') fail("Unexpected control character") else result.append(char)
            }
        }
    }

    private fun escaped(): Char = when (val char = text.getOrNull(position++)) {
        '"', '\\', '/' -> char
        'b' -> '\b'
        'f' -> '\u000c'
        'n' -> '\n'
        'r' -> '\r'
        't' -> '\t'
        'u' -> {
            val digits = text.drop(position).take(4)
            position += 4
            if (!HEX.matches(digits)) fail("Wrong escape")
            digits.toInt(16).toChar()
        }
        else -> fail("Wrong escape")
    }

    private companion object {
        const val MAX_DEPTH = 20
        val NUMBER = Regex("-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?")
        val HEX = Regex("[0-9a-fA-F]{4}")
    }
}
