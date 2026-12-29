package io.github.jnbp.speedwave.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/** A made-up ride for the self-test: three sprints on a skateboard with short stops, and one glitch of the receiver. */
object DemoRide {
    const val ID_PREFIX = "demo-"
    const val SECONDS = 78
    const val RUNS = 3

    /** Top speed in m/s, reached in the second sprint. */
    const val TOP = 11.5f

    private const val GLITCH_AT = 14
    private val sprints = listOf(Triple(2, 20, 7.5f), Triple(29, 22, TOP), Triple(58, 19, 9f))

    fun speedAt(second: Float): Float {
        val (start, length, top) = sprints.firstOrNull { second >= it.first && second <= it.first + it.second } ?: return 0f
        return top * sin(PI * (second - start) / length).coerceAtLeast(0.0).pow(0.8).toFloat()
    }

    /** What the ride really covers up to a second, in metres. */
    fun metresTo(second: Float): Double {
        val step = 0.05f
        return (0 until (second / step).toInt()).sumOf { speedAt(it * step).toDouble() * step }
    }

    /** The fix [elapsedMs] after the start. */
    fun fix(startMs: Long, elapsedMs: Long): Fix {
        val second = elapsedMs / 1000f
        val way = metresTo(second)
        val glitch = second.toInt() == GLITCH_AT
        // A winding way downhill, starting on the Tempelhof field in Berlin.
        return Fix(
            timeMs = startMs + elapsedMs,
            lat = 52.4736 + way * 0.8 / 111_195.0 + if (glitch) 0.01 else 0.0,
            lon = 13.4030 + (way * 0.6 + 14 * sin(way / 35)) / (111_195.0 * cos(Math.toRadians(52.4736))),
            speed = if (glitch) 45f else speedAt(second),
            speedAcc = 0.3f,
            alt = 60f - way.toFloat() * 0.03f,
            accuracy = 4f,
        )
    }
}
