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
    MountainBike("mtb", pauseMs = 45_000, stillMs = 20 * 60_000L),
    Run("run", pauseMs = 30_000),
    Car("car", pauseMs = 120_000),
    Snow("snow", pauseMs = 45_000, lifts = true, stillMs = 45 * 60_000L),
    Skateboard("skateboard", pauseMs = 5_000, pushes = true);

    /** What suits the sport; only a proposal, every mode goes with every sport. */
    val mode: Mode get() = if (this == Snow || this == MountainBike) Mode.Descents else Mode.All

    companion object {
        fun of(id: String?): Profile = entries.firstOrNull { it.id == id } ?: None
    }
}
