package io.github.jnbp.speedwave.core

import java.util.Locale
import kotlin.math.roundToInt

/** Numbers as shown: the live speed whole, a maximum or average with one decimal. */
class SpeedFormat(val unit: SpeedUnit, private val locale: Locale = Locale.getDefault()) {
    fun value(metresPerSecond: Float): Float = metresPerSecond * unit.factor

    // In m/s whole numbers are too coarse.
    fun live(speed: Float): String = if (unit == SpeedUnit.Ms) fine(speed) else value(speed).roundToInt().toString()

    /** The live speed without flicker; [calm] remembers what was shown last. */
    fun calm(speed: Float, calm: CalmNumber, decimal: Boolean = false): String =
        if (decimal || unit == SpeedUnit.Ms) fine(speed) else calm.next(value(speed)).toString()

    fun fine(speed: Float): String = String.format(locale, "%.1f", value(speed))

    fun distance(metres: Double): String = when {
        !unit.metric && metres < 161 -> "${(metres * 3.28084).roundToInt()} ft"
        !unit.metric -> String.format(locale, "%.1f mi", metres / 1609.344)
        metres < 1000 -> "${metres.roundToInt()} m"
        else -> String.format(locale, "%.1f km", metres / 1000)
    }

    fun height(metres: Float): String =
        if (unit.metric) String.format(locale, "%,d m", metres.roundToInt()) else String.format(locale, "%,d ft", (metres * 3.28084f).roundToInt())

    companion object {
        fun duration(ms: Long): String {
            val s = (ms / 1000).coerceAtLeast(0)
            return if (s >= 3600) String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
            else String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60)
        }

        /** Lap times and sprints: 1:09.8 or 4.8. */
        fun lap(ms: Long, locale: Locale = Locale.getDefault()): String {
            val tenths = (ms.coerceAtLeast(0) + 50) / 100
            val minutes = tenths / 600
            return if (minutes == 0L) String.format(locale, "%.1f", tenths / 10.0) else String.format(locale, "%d:%04.1f", minutes, tenths % 600 / 10.0)
        }

        /** Without seconds, for the always-on screen that changes once a minute. */
        fun minutes(ms: Long): String {
            val m = (ms / 60_000).coerceAtLeast(0)
            return String.format(Locale.ROOT, "%d:%02d h", m / 60, m % 60)
        }
    }
}

/** The end of the scale: a round value above the top speed, so a walk and a motorway both fill the dial. */
fun scaleEnd(maxShown: Float): Int = listOf(10, 20, 30, 40, 60, 80, 100, 120, 160, 200, 260, 320, 400).firstOrNull { it >= maxShown * 1.1f } ?: 560
