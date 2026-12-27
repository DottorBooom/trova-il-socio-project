package io.github.dottorbooom.trovailsocio.engine

/*
 * The estimate must come out the same, to the last bit, on a phone and on a PC. Java leaves the last
 * bit of Math.exp, Math.log and Math.pow to each platform, and does not promise that the numbers of
 * SplittableRandom stay the same from one version to the next. Everything here uses only operations
 * that are exactly defined everywhere.
 *
 * portableExp and portableLn are translations of e_exp.c and e_log.c of fdlibm:
 *
 * Copyright (C) 1993 by Sun Microsystems, Inc. All rights reserved.
 * Developed at SunSoft, a Sun Microsystems, Inc. business.
 * Permission to use, copy, modify, and distribute this software is freely granted, provided that
 * this notice is preserved.
 */

/**
 * Names everything in this file. It is written in exported games: change it with any change that can
 * move a single bit of a result, or old games would seem to be repeated wrongly.
 */
public const val ENGINE_MATH: String = "portable-1"

private const val LN2_HIGH = 6.93147180369123816490e-01
private const val LN2_LOW = 1.90821492927058770002e-10
private const val INVERSE_LN2 = 1.44269504088896338700e+00
private const val TWO_POW_54 = 1.80143985094819840000e+16
private const val TWO_POW_MINUS_1000 = 9.33263618503218878990e-302

private fun highWord(x: Double) = (x.toRawBits() ushr 32).toInt()

private fun withHighWord(x: Double, high: Int) =
    Double.fromBits((high.toLong() shl 32) or (x.toRawBits() and 0xffffffffL))

/** Adds [power] to the exponent of [x]. */
private fun timesPowerOfTwo(x: Double, power: Int) = Double.fromBits(x.toRawBits() + (power.toLong() shl 52))

internal fun portableExp(value: Double): Double {
    val high = highWord(value) and 0x7fffffff
    if (high >= 0x40862E42) {
        if (value.isNaN()) return value
        if (value > 7.09782712893383973096e+02) return Double.POSITIVE_INFINITY
        if (value < -7.45133219101941108420e+02) return 0.0
    }
    // Reduced to a number close to 0, times 2 to the power of k.
    var x = value
    var hi = 0.0
    var lo = 0.0
    var k = 0
    if (high > 0x3fd62e42) {
        k = when {
            high >= 0x3FF0A2B2 -> (INVERSE_LN2 * x + if (x < 0) -0.5 else 0.5).toInt()
            x < 0 -> -1
            else -> 1
        }
        hi = x - k * LN2_HIGH
        lo = k * LN2_LOW
        x = hi - lo
    } else if (high < 0x3e300000) {
        return 1.0 + x
    }
    val t = x * x
    val c = x - t * (1.66666666666666019037e-01 + t * (-2.77777777770155933842e-03 +
        t * (6.61375632143793436117e-05 + t * (-1.65339022054652515390e-06 + t * 4.13813679705723846039e-08))))
    if (k == 0) return 1.0 - ((x * c) / (c - 2.0) - x)
    val y = 1.0 - ((lo - (x * c) / (2.0 - c)) - hi)
    if (k >= -1021) return timesPowerOfTwo(y, k)
    return timesPowerOfTwo(y, k + 1000) * TWO_POW_MINUS_1000
}

internal fun portableLn(value: Double): Double {
    if (value == 0.0) return Double.NEGATIVE_INFINITY
    if (value.isNaN() || value < 0) return Double.NaN
    if (value == Double.POSITIVE_INFINITY) return value
    // Written as 2 to the power of k times 1 + f.
    val isSubnormal = highWord(value) < 0x00100000
    val scaled = if (isSubnormal) value * TWO_POW_54 else value
    val fraction = highWord(scaled) and 0x000fffff
    val carry = (fraction + 0x95f64) and 0x100000
    val k = (highWord(scaled) shr 20) - 1023 + (carry shr 20) - if (isSubnormal) 54 else 0
    val f = withHighWord(scaled, fraction or (carry xor 0x3ff00000)) - 1.0
    val high = k * LN2_HIGH
    val low = k * LN2_LOW
    if ((0x000fffff and (2 + fraction)) < 3) {
        if (f == 0.0) return if (k == 0) 0.0 else high + low
        val r = f * f * (0.5 - 0.33333333333333333 * f)
        return if (k == 0) f - r else high - ((r - low) - f)
    }
    val s = f / (2.0 + f)
    val z = s * s
    val w = z * z
    val t1 = w * (3.999999999940941908e-01 + w * (2.222219843214978396e-01 + w * 1.531383769920937332e-01))
    val t2 = z * (6.666666666666735130e-01 + w * (2.857142874366239149e-01 +
        w * (1.818357216161805012e-01 + w * 1.479819860511658591e-01)))
    val r = t2 + t1
    return if (((fraction - 0x6147a) or (0x6b851 - fraction)) > 0) {
        val half = 0.5 * f * f
        if (k == 0) f - (half - s * (half + r)) else high - ((half - (s * (half + r) + low)) - f)
    } else {
        if (k == 0) f - s * (f - r) else high - ((s * (f - r) - low) - f)
    }
}

internal fun portablePower(base: Double, exponent: Int): Double {
    require(exponent >= 0) { "Negative exponent: $exponent" }
    var result = 1.0
    repeat(exponent) { result *= base }
    return result
}

/** For a [base] that is not negative. Less precise than the version for whole exponents. */
internal fun portablePower(base: Double, exponent: Double): Double {
    require(!(base < 0)) { "Negative base: $base" }
    return if (exponent == 0.0 || base == 1.0) 1.0 else portableExp(exponent * portableLn(base))
}

/** The SplitMix64 generator, with the same numbers that java.util.SplittableRandom gives today. */
internal class PortableRandom(private var state: Long) {
    private fun next(): Long {
        state += -0x61c8864680b583ebL
        return state
    }

    /** From 0, included, to 1, excluded. */
    fun nextDouble(): Double {
        var z = next()
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return ((z xor (z ushr 31)) ushr 11) * (1.0 / (1L shl 53))
    }

    private fun nextInt(): Int {
        var z = next()
        z = (z xor (z ushr 33)) * 0x62a9d9ed799705f5L
        return (((z xor (z ushr 28)) * -0x34db2f5a3773ca4dL) ushr 32).toInt()
    }

    /** From [from], included, to [until], excluded, which must be greater. */
    fun nextInt(from: Int, until: Int): Int {
        val bound = until - from
        val mask = bound - 1
        val bits = nextInt()
        if (bound and mask == 0) return (bits and mask) + from
        // Draws again in the few cases that would make the first numbers more likely.
        var candidate = bits ushr 1
        var result = candidate % bound
        while (candidate + mask - result < 0) {
            candidate = nextInt() ushr 1
            result = candidate % bound
        }
        return result + from
    }
}
