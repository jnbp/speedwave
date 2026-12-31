package io.github.jnbp.speedwave.shared

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import io.github.jnbp.speedwave.core.CalmNumber
import io.github.jnbp.speedwave.core.SpeedFormat
import io.github.jnbp.speedwave.core.SpeedUnit
import java.util.Locale
import kotlin.math.abs

/**
 * Glides from one fix of the receiver to the next instead of jumping once a second; a real change
 * of pace is followed at once. [value] in the unit shown.
 */
@Composable
fun glide(value: Float): State<Float> {
    val before = remember { floatArrayOf(value) }
    val quick = abs(value - before[0]) > QUICK
    val shown = animateFloatAsState(
        value, if (quick) tween(380, easing = LinearOutSlowInEasing) else tween(1_000, easing = LinearEasing), label = "speed",
    )
    SideEffect { before[0] = value }
    return shown
}

/** The live speed as text: a calm whole number, or with one decimal. */
@Composable
fun calmSpeed(metresPerSecond: Float, format: SpeedFormat, decimal: Boolean): State<String> {
    val value by glide(format.value(metresPerSecond))
    val fine = decimal || format.unit == SpeedUnit.Ms
    val calm = remember(format.unit, fine) { CalmNumber() }
    return remember(format.unit, fine) {
        derivedStateOf { if (fine) String.format(Locale.getDefault(), "%.1f", value.coerceAtLeast(0f)) else calm.next(value).toString() }
    }
}

private const val QUICK = 2.5f
