package io.github.jnbp.speedwave.core

/** Tells when a new maximum is worth a buzz: once the peak is over, and not for the first one of a ride. */
class PeakAlert {
    private var known = 0f

    fun update(speed: Float, max: Float): Boolean {
        if (max < WORTH || max < known + STEP || speed > max - PAST) return false
        val first = known == 0f
        known = max
        return !first
    }

    private companion object {
        const val WORTH = 3f
        const val STEP = 0.28f
        const val PAST = 0.5f
    }
}

/** Tells when a speed limit of one's own is passed; again only after dropping well below it. */
class LimitAlert {
    private var over = false

    /** [limit] in m/s; 0: none. */
    fun update(speed: Float, limit: Float): Boolean {
        if (limit <= 0f || speed < limit * 0.92f) over = false
        if (limit <= 0f || over || speed <= limit) return false
        over = true
        return true
    }
}

/** The shortest time from a standstill to [target] m/s, in ms; null when it was never reached. Between two fixes the speed is taken as even. */
fun accelerationMs(points: List<TrackPoint>, target: Float): Long? {
    var best: Long? = null
    var from = -1L
    for (i in 1..points.lastIndex) {
        val a = points[i - 1]
        val b = points[i]
        if (b.timeMs - a.timeMs > 5_000) from = -1
        if (a.speed < 0.5f) from = a.timeMs
        if (from >= 0 && a.speed < target && b.speed >= target) {
            val at = a.timeMs + ((b.timeMs - a.timeMs) * (target - a.speed) / (b.speed - a.speed)).toLong()
            if (a.trusted && b.trusted) best = minOf(best ?: Long.MAX_VALUE, at - from)
            from = -1
        }
    }
    return best
}
