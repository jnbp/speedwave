package io.github.jnbp.speedwave.core

/** What is counted, whatever the sport. */
enum class Mode(val id: String) {
    /** The way as a whole, split at stops. */
    All("all"),

    /** Ways down on their own; lifts, shuttles and pushing up do not count. */
    Descents("descents"),

    /** Passing the same place again in the same direction completes a lap. */
    Laps("laps"),

    /** From a standstill to a chosen speed, attempt by attempt. */
    Sprint("sprint");

    companion object {
        fun of(id: String?): Mode = entries.firstOrNull { it.id == id } ?: All
    }
}

/**
 * How a measurement counts. [target]: the speed of a sprint in m/s. [day]: a whole day, during
 * which breaks end nothing and the receiver rests where nothing happens.
 */
data class Counting(val mode: Mode = Mode.All, val target: Float = 30 / 3.6f, val day: Boolean = false) {
    fun encode(): String = "${mode.id};$target;${if (day) 1 else 0}"

    companion object {
        fun decode(text: String?): Counting {
            val parts = text.orEmpty().split(';')
            val target = parts.getOrNull(1)?.toFloatOrNull()?.takeIf { it.isFinite() && it > 0f } ?: Counting().target
            return Counting(Mode.of(parts[0]), target, parts.getOrNull(2) == "1")
        }
    }
}

/** One time round. */
data class Lap(val number: Int, val startMs: Long, val endMs: Long, val startIndex: Int, val endIndex: Int, val max: Float, val distance: Double) {
    val ms: Long get() = endMs - startMs
}

/** From a standstill to the target. */
data class Sprint(val number: Int, val startMs: Long, val ms: Long, val startIndex: Int, val endIndex: Int)

/** Length of a day with one's own end: when it is over, or 0 when that time has passed already. */
fun dayEndMs(nowMs: Long, minuteOfDay: Int, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): Long {
    if (minuteOfDay < 0) return 0L
    val today = java.time.Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
    val end = today.atTime(minuteOfDay / 60 % 24, minuteOfDay % 60).atZone(zone).toInstant().toEpochMilli()
    return if (end - nowMs > 5 * 60_000L) end else 0L
}
