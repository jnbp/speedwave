package io.github.jnbp.speedwave.core

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** One position as the receiver reported it. Speeds in m/s, lengths in metres, NaN where unknown. */
data class Fix(
    val timeMs: Long,
    val lat: Double,
    val lon: Double,
    val speed: Float,
    val speedAcc: Float = Float.NaN,
    val alt: Float = Float.NaN,
    val accuracy: Float = Float.NaN,
)

/** A fix the engine accepted. [trusted]: precise enough to count for a maximum. */
data class TrackPoint(
    val timeMs: Long,
    val lat: Double,
    val lon: Double,
    val speed: Float,
    val alt: Float,
    val trusted: Boolean,
)

private const val EARTH_RADIUS = 6_371_000.0

fun metresBetween(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2) * sin(dLat / 2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
    return 2 * EARTH_RADIUS * asin(sqrt(a.coerceIn(0.0, 1.0)))
}
