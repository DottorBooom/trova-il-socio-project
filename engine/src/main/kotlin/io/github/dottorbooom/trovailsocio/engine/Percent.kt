package io.github.dottorbooom.trovailsocio.engine

import kotlin.math.roundToInt

/** A probability as the app shows it, in any language: never 0% or 100% unless it is certain. */
public fun percent(value: Double): String = when {
    value > 0 && value < 0.01 -> "<1%"
    value < 1 && value > 0.99 -> ">99%"
    else -> "${(value * 100).roundToInt()}%"
}
