package io.github.jnbp.speedwave.core

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Keeps a whole number from flickering: at an even pace the receiver wavers around 17.5, and the
 * number would jump between 17 and 18. It changes only once the value has clearly left it.
 */
class CalmNumber {
    private var shown = 0
    private var known = false

    fun next(value: Float): Int {
        if (!known || abs(value - shown) > LEAVE || value < 0.05f) shown = value.roundToInt()
        known = true
        return shown
    }

    private companion object {
        const val LEAVE = 0.72f
    }
}
