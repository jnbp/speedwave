package io.github.jnbp.speedwave.core

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot

/**
 * Finds the laps by itself: the first place passed twice in the same direction becomes the
 * finishing line. So it does not matter where "Start" was pressed or how one got to the track.
 */
internal class LapCounter(private val track: List<TrackPoint>) {
    /** Metres covered up to each point. */
    private val way = ArrayList<Double>()
    private val found = ArrayList<Lap>()

    private var lineAt = -1

    /** Length of the first lap over the line. */
    private var lineWay = 0.0
    private var crossedMs = 0L
    private var crossedIndex = 0

    val laps: List<Lap> get() = found
    val lineIndex: Int get() = lineAt

    /** Start of the lap going on; 0 before the line is known. */
    val lapStartMs: Long get() = if (lineAt >= 0) crossedMs else 0L
    val lapStartIndex: Int get() = crossedIndex

    /** To be called after every point added to the track. */
    fun follow() {
        val j = track.lastIndex
        if (j < 0) return
        way += if (j == 0) 0.0 else way[j - 1] + metres(track[j - 1], track[j])
        if (j < 2 || track[j].speed < SLOW || track[j].timeMs - track[j - 1].timeMs > GAP_MS) return
        if (lineAt < 0) return search(j, 0)
        val ms = crossing(lineAt, j, WIDTH, ROUGHLY)
        if (ms != null && ms - crossedMs >= LEAST_MS && way[j] - way[crossedIndex] >= maxOf(LEAST_METRES, lineWay / 2)) return done(ms, j)
        // Gone from that line for long, perhaps it was only a loop on the way to the track: look for another one.
        if (way[j] - way[crossedIndex] > lineWay * 2 + LEAST_METRES) search(j, crossedIndex)
    }

    private fun search(j: Int, after: Int) {
        val now = track[j].timeMs
        var best = -1
        var bestMs = 0L
        var bestAway = Double.MAX_VALUE
        var i = j - 1
        while (i > after && now - track[i].timeMs < LONGEST_MS) {
            i--
            if (now - track[i].timeMs < LEAST_MS || way[j] - way[i] < LEAST_METRES || track[i].speed < SLOW) continue
            // Far away: skip the test that costs more.
            if (abs(track[i].lat - track[j].lat) > 0.001) continue
            val ms = crossing(i, j, FIRST_WIDTH, SAME_WAY) ?: continue
            val away = metres(track[i], track[j])
            if (away < bestAway) {
                bestAway = away
                best = i
                bestMs = ms
            }
        }
        if (best < 0) return
        // A single lap over the line before was none.
        if (found.count { it.startIndex >= lineAt } == 1) found.removeAt(found.lastIndex)
        lineAt = best
        crossedMs = track[best].timeMs
        crossedIndex = best
        lineWay = way[j] - way[best]
        done(bestMs, j)
    }

    private fun done(ms: Long, j: Int) {
        val top = (crossedIndex..j).filter { track[it].trusted }.maxOfOrNull { track[it].speed } ?: 0f
        found += Lap(found.size + 1, crossedMs, ms, crossedIndex, j, top, way[j] - way[crossedIndex])
        crossedMs = ms
        crossedIndex = j
    }

    /** When the way from the point before [j] to [j] passes the line across point [i], going the same way; null: it does not. */
    private fun crossing(i: Int, j: Int, width: Double, same: Double): Long? {
        val p = track[i]
        val east = METRES * cos(Math.toRadians(p.lat))
        fun x(t: TrackPoint) = (t.lon - p.lon) * east
        fun y(t: TrackPoint) = (t.lat - p.lat) * METRES
        // Over two steps, so that the wavering of the receiver turns the line less.
        val back = track[(i - 1).coerceAtLeast(0)]
        val next = track[i + 1]
        val length = hypot(x(next) - x(back), y(next) - y(back))
        if (length < 0.5) return null
        val ux = (x(next) - x(back)) / length
        val uy = (y(next) - y(back)) / length
        val a = track[j - 1]
        val b = track[j]
        val before = x(a) * ux + y(a) * uy
        val after = x(b) * ux + y(b) * uy
        if (before >= 0 || after < 0) return null
        val run = hypot(x(b) - x(a), y(b) - y(a))
        if (run < 0.5 || (after - before) / run < same) return null
        val share = -before / (after - before)
        val side = (x(a) + (x(b) - x(a)) * share) * -uy + (y(a) + (y(b) - y(a)) * share) * ux
        return if (abs(side) > width) null else a.timeMs + ((b.timeMs - a.timeMs) * share).toLong()
    }

    /** How far behind (positive) or ahead of the best lap, at the same point of the way; null while there is nothing to compare. */
    fun deltaMs(nowMs: Long): Long? {
        val best = found.filter { it.startIndex >= lineAt }.minByOrNull { it.ms } ?: return null
        val done = way.last() - way[crossedIndex]
        if (done < best.distance * 0.05 || done > best.distance) return null
        val goal = way[best.startIndex] + done
        var low = best.startIndex
        var high = best.endIndex
        while (low < high) {
            val middle = (low + high) / 2
            if (way[middle] < goal) low = middle + 1 else high = middle
        }
        if (low == 0) return null
        val step = way[low] - way[low - 1]
        val share = if (step > 0) ((goal - way[low - 1]) / step).coerceIn(0.0, 1.0) else 0.0
        val at = track[low - 1].timeMs + ((track[low].timeMs - track[low - 1].timeMs) * share).toLong()
        return (minOf(nowMs, track.last().timeMs) - crossedMs) - (at - best.startMs)
    }

    private fun metres(a: TrackPoint, b: TrackPoint) = metresBetween(a.lat, a.lon, b.lat, b.lon)

    private companion object {
        const val METRES = 111_195.0
        const val SLOW = 1.5f
        const val GAP_MS = 5_000L
        const val FIRST_WIDTH = 10.0
        const val WIDTH = 15.0
        const val SAME_WAY = 0.6
        const val ROUGHLY = 0.05
        const val LEAST_MS = 7_000L
        const val LEAST_METRES = 40.0
        const val LONGEST_MS = 30 * 60_000L
    }
}

/** Every attempt from a standstill to [target] m/s. Between two fixes the speed is taken as even. */
internal class SprintCounter(private val track: List<TrackPoint>, private val target: Float) {
    private val found = ArrayList<Sprint>()
    private var from = -1
    private var peak = 0f

    val sprints: List<Sprint> get() = found

    /** Start of the attempt going on; -1: none. */
    val startIndex: Int get() = if (peak > 0f) from else -1

    fun follow() {
        val i = track.lastIndex
        if (i < 0) return
        val b = track[i]
        val a = track.getOrNull(i - 1)
        if (a != null && b.timeMs - a.timeMs > 5_000) from = -1
        if (b.speed < STILL) {
            from = i
            peak = 0f
            return
        }
        if (from < 0 || a == null) return
        peak = maxOf(peak, b.speed)
        if (b.speed >= target) {
            val at = a.timeMs + ((b.timeMs - a.timeMs) * ((target - a.speed) / (b.speed - a.speed)).coerceIn(0f, 1f)).toLong()
            if (a.trusted && b.trusted) found += Sprint(found.size + 1, track[from].timeMs, at - track[from].timeMs, from, i)
            from = -1
            peak = 0f
        } else if (peak > GIVEN_UP && b.speed < peak * 0.5f) {
            // Rolling out: this one leads nowhere any more.
            from = -1
            peak = 0f
        }
    }

    private companion object {
        const val STILL = 0.5f
        const val GIVEN_UP = 2.5f
    }
}
