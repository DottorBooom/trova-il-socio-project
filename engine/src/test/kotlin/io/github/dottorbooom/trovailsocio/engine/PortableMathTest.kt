package io.github.dottorbooom.trovailsocio.engine

import java.util.SplittableRandom
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Java defines StrictMath to the last bit, as the results of fdlibm: the reference for [portableExp] and [portableLn]. */
class PortableMathTest {
    private val special = listOf(
        0.0, -0.0, 1.0, -1.0, 0.5, 2.0, 1e-300, 1e-310, Double.MIN_VALUE, Double.MAX_VALUE, 709.78, 709.79, 710.0,
        -708.4, -740.0, -745.13, -745.14, -746.0, 1e-9, -1e-9, 0.34657, 0.34658, 1.0397, 1.0398, -1.0397, -1.0398,
        Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NaN,
    )

    private fun assertSameBits(expected: Double, actual: Double, about: Any) = assertEquals(expected.toBits(), actual.toBits(), "$about")

    @Test
    fun `exp is the same as the strict one, bit by bit`() {
        val random = SplittableRandom(1)
        special.forEach { assertSameBits(StrictMath.exp(it), portableExp(it), it) }
        repeat(2_000_000) {
            val x = when (it % 3) {
                0 -> random.nextDouble(-60.0, 10.0)
                1 -> random.nextDouble(-2.0, 2.0)
                else -> random.nextDouble(-750.0, 715.0)
            }
            assertSameBits(StrictMath.exp(x), portableExp(x), x)
        }
    }

    @Test
    fun `ln is the same as the strict one, bit by bit`() {
        val random = SplittableRandom(2)
        special.forEach { assertSameBits(StrictMath.log(it), portableLn(it), it) }
        repeat(2_000_000) {
            val x = when (it % 3) {
                0 -> random.nextDouble()
                1 -> random.nextDouble(0.9, 1.1)
                else -> abs(Double.fromBits(random.nextLong()))
            }
            assertSameBits(StrictMath.log(x), portableLn(x), x)
        }
    }

    @Test
    fun `limits of exp and ln`() {
        assertEquals(1.0, portableExp(0.0))
        assertEquals(1.0, portableExp(-0.0))
        assertEquals(Double.POSITIVE_INFINITY, portableExp(709.7827128933841))
        assertTrue(portableExp(709.782712893384).isFinite())
        assertEquals(Double.MIN_VALUE, portableExp(-745.1332191019411))
        assertEquals(0.0, portableExp(-745.1332191019412))
        assertEquals(Double.POSITIVE_INFINITY, portableExp(Double.POSITIVE_INFINITY))
        assertEquals(0.0, portableExp(Double.NEGATIVE_INFINITY))
        assertTrue(portableExp(Double.NaN).isNaN())
        assertEquals(0.0, portableLn(1.0))
        assertEquals(Double.NEGATIVE_INFINITY, portableLn(0.0))
        assertEquals(Double.NEGATIVE_INFINITY, portableLn(-0.0))
        for (invalid in listOf(-1.0, -Double.MIN_VALUE, Double.NEGATIVE_INFINITY, Double.NaN)) assertTrue(portableLn(invalid).isNaN())
        assertEquals(Double.POSITIVE_INFINITY, portableLn(Double.POSITIVE_INFINITY))
    }

    @Test
    fun `limits of powers`() {
        for (base in listOf(0.0, 0.3, 1.0, 2.5, Double.POSITIVE_INFINITY)) {
            assertEquals(1.0, portablePower(base, 0))
            assertEquals(1.0, portablePower(base, 0.0))
        }
        for (exponent in listOf(1, 3)) assertEquals(0.0, portablePower(0.0, exponent))
        assertEquals(0.0, portablePower(0.0, 0.7))
        assertEquals(Double.POSITIVE_INFINITY, portablePower(0.0, -0.7))
        assertEquals(-8.0, portablePower(-2.0, 3))
        assertEquals(Double.POSITIVE_INFINITY, portablePower(1e200, 2))
        assertEquals(0.0, portablePower(1e-200, 2))
        assertEquals(Double.POSITIVE_INFINITY, portablePower(1e200, 2.0))
        assertEquals(0.0, portablePower(1e-200, 2.0))
        assertTrue(portablePower(Double.NaN, 2).isNaN())
        assertTrue(portablePower(Double.NaN, 0.5).isNaN())
        assertFailsWith<IllegalArgumentException> { portablePower(2.0, -1) }
        assertFailsWith<IllegalArgumentException> { portablePower(-2.0, 0.5) }
    }

    /** Powers, unlike [portableExp] and [portableLn], are not those of StrictMath: only close to them. */
    @Test
    fun `powers are close to the strict ones`() {
        val random = SplittableRandom(3)
        fun largestErrors(count: Int, sample: () -> Pair<Double, Double>): Pair<Double, Double> {
            var relative = 0.0
            var absolute = 0.0
            repeat(count) {
                val (expected, actual) = sample()
                absolute = maxOf(absolute, abs(actual - expected))
                if (expected != 0.0) relative = maxOf(relative, abs(actual - expected) / expected)
            }
            return relative to absolute
        }
        // As the engine uses them: chances to the power of a number of cards or of players.
        val whole = largestErrors(1_000_000) {
            val base = random.nextDouble()
            val exponent = random.nextInt(0, 9)
            StrictMath.pow(base, exponent.toDouble()) to portablePower(base, exponent)
        }
        val real = largestErrors(1_000_000) {
            val base = random.nextDouble(1e-3, 10.0)
            val exponent = random.nextDouble(-5.0, 5.0)
            StrictMath.pow(base, exponent) to portablePower(base, exponent)
        }
        println("whole exponents: relative ${whole.first}, absolute ${whole.second}; real exponents: relative ${real.first}")
        assertTrue(whole.first < 1e-15 && whole.second < 5e-16, "$whole")
        assertTrue(real.first < 1e-14, "$real")
    }

    @Test
    fun `random numbers are those of SplittableRandom`() {
        for (seed in listOf(0L, 1L, -1L, 987654321L, Long.MIN_VALUE)) {
            val expected = SplittableRandom(seed)
            val actual = PortableRandom(seed)
            repeat(20_000) {
                val from = it % 7
                val until = from + 1 + it % 40
                assertEquals(expected.nextInt(from, until), actual.nextInt(from, until))
                assertSameBits(expected.nextDouble(), actual.nextDouble(), it)
                // Large ranges are where numbers are often drawn again.
                assertEquals(expected.nextInt(0, 1_500_000_000), actual.nextInt(0, 1_500_000_000))
            }
        }
        assertTrue(PortableRandom(5).let { random -> List(10) { random.nextInt(3, 4) } }.all { it == 3 })
    }
}
