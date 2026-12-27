package io.github.dottorbooom.trovailsocio.engine

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class JsonTest {
    @Test
    fun `texts and structures survive`() {
        val value = mapOf("a \"b\" \\ \n\t\u0001 è 🂡" to listOf(true, false, null, emptyList<Any>(), emptyMap<String, Any>()), "b" to "")
        for (levels in 0..3) assertEquals(value, readJson(writeJson(value, levels)))
        assertEquals("aA/\n", readJson(" \"a\\u0041\\/\\n\" "))
    }

    @Test
    fun `no bit of a number is lost`() {
        val random = Random(1)
        val numbers = listOf(0.0, -0.0, Double.MIN_VALUE, Double.MAX_VALUE, 0.05f.toDouble(), 1e-5, 1e21) +
            List(5_000) { Double.fromBits(random.nextLong()) }.filter { it.isFinite() } + List(5_000) { random.nextDouble() }
        for (number in numbers) {
            assertEquals(number.toBits(), (readJson(writeJson(number)) as JsonNumber).text.toDouble().toBits())
        }
        assertFailsWith<IllegalArgumentException> { writeJson(Double.NaN) }
    }

    @Test
    fun `what is not JSON is refused`() {
        val wrong = listOf(
            "", " ", "{", "[1,", "[1 2]", "[1,]", "{\"a\"}", "{\"a\":1,}", "{a:1}", "{\"a\":1,\"a\":2}", "01", "1.", "+1", "NaN", "nul",
            "\"a", "\"\\x\"", "\"\\u12\"", "\"\n\"", "1 1", "[".repeat(100),
        )
        for (text in wrong) assertFailsWith<JsonException>(text) { readJson(text) }
    }
}
