package io.github.jnbp.speedwave.core

/**
 * What is being measured. Every profile shows the same screens; it only tunes where one run ends
 * and the next begins, and adds a few values. [None] works for everything.
 */
enum class Profile(
    val id: String,
    /** A stop at least this long ends a run. */
    val pauseMs: Long,
    /** Separate lift rides from runs, and list only runs that lose height. */
    val lifts: Boolean = false,
    /** Best sprint and best push. */
    val pushes: Boolean = false,
    /** Ask whether to stop after standing still this long. */
    val stillMs: Long = 10 * 60_000L,
) {
    None("none", pauseMs = 20_000),
    Bike("bike", pauseMs = 45_000),
    Run("run", pauseMs = 30_000),
    Car("car", pauseMs = 120_000),
    Snow("snow", pauseMs = 45_000, lifts = true, stillMs = 45 * 60_000L),
    Skateboard("skateboard", pauseMs = 5_000, pushes = true);

    companion object {
        fun of(id: String?): Profile = entries.firstOrNull { it.id == id } ?: None
    }
}
