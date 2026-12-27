package io.github.dottorbooom.trovailsocio.engine

import java.util.SplittableRandom
import kotlin.math.abs
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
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
    fun `powers are right within rounding`() {
        for (base in listOf(0.0, 0.1, 0.77, 1.0)) for (exponent in 0..8) {
            assertEquals(base.pow(exponent), portablePower(base, exponent), 1e-15)
        }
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
