package io.github.jnbp.speedwave.core

/** How often the receiver is asked on a whole day: every second on the way, seldom where nothing happens. */
object GpsPace {
    const val FULL_MS = 1_000L
    const val LIFT_MS = 4_000L
    const val REST_MS = 10_000L
    private const val STILL_MS = 2 * 60_000L

    fun of(counting: Counting, onLift: Boolean, stillMs: Long): Long = when {
        // A sprint begins from a standstill: that moment must not be missed.
        !counting.day || counting.mode == Mode.Sprint -> FULL_MS
        stillMs >= STILL_MS -> REST_MS
        onLift -> LIFT_MS
        else -> FULL_MS
    }
}
