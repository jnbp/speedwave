package io.github.jnbp.speedwave.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow

enum class SegmentKind { Run, Lift, Other }

/** A stretch of movement: a run, a ride on a lift, or [SegmentKind.Other] (moved, but not worth a line). */
data class Segment(
    val kind: SegmentKind,
    val startIndex: Int,
    val endIndex: Int,
    val startMs: Long,
    val endMs: Long,
    val distance: Double,
    val movingMs: Long,
    val max: Float,
    val drop: Float,
    /** From the last near-standstill to the peak. */
    val sprintMs: Long,
    /** Most speed gained within [PUSH_WINDOW_MS], an estimate from GPS alone. */
    val push: Float,
) {
    val average: Float get() = if (movingMs > 0) (distance / (movingMs / 1000.0)).toFloat() else 0f
}

data class Summary(
    val startMs: Long,
    val lastMs: Long,
    val speed: Float,
    val max: Float,
    val distance: Double,
    val movingMs: Long,
    val ascent: Float,
    val descent: Float,
    val runs: List<Segment>,
    /** The run going on, also the last entry of [runs]; null while standing or on a lift. */
    val current: Segment?,
    val onLift: Boolean,
    /** Time since the last movement. */
    val stillMs: Long,
    /** Everything that moved, lifts included, in order. */
    val parts: List<Segment> = emptyList(),
    val laps: List<Lap> = emptyList(),
    val sprints: List<Sprint> = emptyList(),
) {
    val elapsedMs: Long get() = (lastMs - startMs).coerceAtLeast(0)
    val averageMoving: Float get() = if (movingMs > 0) (distance / (movingMs / 1000.0)).toFloat() else 0f
    val averageTotal: Float get() = if (elapsedMs > 0) (distance / (elapsedMs / 1000.0)).toFloat() else 0f
    val fastest: Segment? get() = runs.maxByOrNull { it.max }
    /** Metres down on the runs alone. */
    val runDrop: Float get() = runs.sumOf { it.drop.coerceAtLeast(0f).toDouble() }.toFloat()
    val bestLap: Lap? get() = laps.minByOrNull { it.ms }
    val bestSprint: Sprint? get() = sprints.minByOrNull { it.ms }
    val bestPush: Float get() = runs.maxOfOrNull { it.push } ?: 0f
}

/**
 * Turns fixes into speeds, runs and totals.
 *
 * The maximum is the number people care about most and the one a single bad fix ruins, so it is
 * guarded twice: a jump no board, bike or car can make is held back until the next fix confirms
 * it, and a peak counts only as far as a neighbouring fix supports it.
 */
class SpeedEngine(val profile: Profile, private val startMs: Long, val counting: Counting = Counting()) {
    private val track = ArrayList<TrackPoint>()

    /** Ways up are told from ways down. */
    private val splits = profile.lifts || counting.mode == Mode.Descents
    private val pauseMs = if (counting.mode == Mode.Descents) max(profile.pauseMs, DESCENT_PAUSE_MS) else profile.pauseMs
    private val minDrop = if (profile.lifts) RUN_MIN_DROP else SMALL_DROP
    internal val laps = if (counting.mode == Mode.Laps) LapCounter(track) else null
    internal val sprints = if (counting.mode == Mode.Sprint) SprintCounter(track, counting.target) else null

    /** Highest point of the way up, lowest of the way down going on. */
    private var turnIndex = -1
    private val closed = ArrayList<Segment>()
    private var last: Fix? = null
    private var pending: Fix? = null
    private var nowMs = startMs
    private var live = 0f

    // The open segment: from which point, of which kind, and when it last moved.
    private var openFrom = -1
    private var openKind = SegmentKind.Run
    private var lastMoveMs = startMs
    private var lastMoveIndex = -1

    // Real movement, for the question after a long stop: fast enough, or away from where it stood.
    private var realMoveMs = startMs
    private var anchor: Fix? = null

    private var smoothAlt = Float.NaN
    private var altMs = 0L
    private var refAlt = Float.NaN
    private var ascent = 0f
    private var descent = 0f

    val points: List<TrackPoint> get() = track

    /** Returns false when the fix was held back or thrown away. */
    fun add(fix: Fix): Boolean {
        val before = last
        if (before != null && fix.timeMs <= before.timeMs) return false
        nowMs = max(nowMs, fix.timeMs)
        val speed = speedOf(fix, before) ?: return false
        val measured = fix.copy(speed = speed)
        if (before != null && !plausible(before, measured)) {
            val held = pending
            if (held == null || fix.timeMs - held.timeMs > PENDING_MS || !plausible(held, measured)) {
                pending = measured
                return false
            }
            // Two fixes in a row agree: the jump was real (a gap in reception, not a glitch).
        }
        pending = null
        accept(measured)
        return true
    }

    /** Time passes without a fix (tunnel, indoors): the clock runs on, an old speed does not stay on the dial. */
    fun tick(timeMs: Long) {
        nowMs = max(nowMs, timeMs)
        val seen = last?.timeMs ?: startMs
        if (nowMs - seen > STALE_MS) live = 0f
        closeIfPaused()
    }

    private fun speedOf(fix: Fix, before: Fix?): Float? {
        if (!fix.speed.isNaN() && fix.speed >= 0f) return if (fix.speed < STILL_SPEED) 0f else fix.speed
        if (before == null) return 0f
        if (!fix.accuracy.isNaN() && fix.accuracy > ROUGH_METRES) return null
        val seconds = (fix.timeMs - before.timeMs) / 1000.0
        val derived = (metresBetween(before.lat, before.lon, fix.lat, fix.lon) / seconds).toFloat()
        return if (derived < STILL_SPEED) 0f else derived
    }

    private fun plausible(from: Fix, to: Fix): Boolean {
        if (to.speed > MAX_SPEED) return false
        val seconds = max(0.5f, (to.timeMs - from.timeMs) / 1000f)
        val change = to.speed - from.speed
        // A fall may stop anyone at once; only gaining speed is limited.
        return change <= MAX_GAIN * seconds + 0.5f
    }

    private fun accept(fix: Fix) {
        last = fix
        live = fix.speed
        val trusted = (fix.accuracy.isNaN() || fix.accuracy <= TRUST_METRES) &&
            (fix.speedAcc.isNaN() || fix.speedAcc <= TRUST_SPEED)
        track += TrackPoint(fix.timeMs, fix.lat, fix.lon, fix.speed, climb(fix), trusted)
        val index = track.lastIndex
        laps?.follow()
        sprints?.follow()
        val from = anchor
        val reach = max(LEFT_METRES, if (fix.accuracy.isNaN()) 0f else fix.accuracy * 2)
        val left = from == null || metresBetween(from.lat, from.lon, fix.lat, fix.lon) > reach
        if (left) anchor = fix
        if (from != null && left || openFrom >= 0 && trusted && fix.speed >= REAL_SPEED) realMoveMs = fix.timeMs
        if (fix.speed > 0f) {
            if (openFrom < 0) {
                closeIfPaused()
                // One moving fix may be noise, the second one starts the run (at the first).
                if (index > 0 && track[index - 1].speed > 0f && fix.timeMs - track[index - 1].timeMs < pauseMs) {
                    openFrom = max(index - 2, 0).let { if (track[it].speed == 0f || it == 0) it else index - 1 }
                    openKind = SegmentKind.Run
                }
            } else if (fix.timeMs - lastMoveMs > pauseMs) {
                close(stopIndex())
            }
            lastMoveMs = fix.timeMs
            lastMoveIndex = index
        }
        if (splits && openFrom >= 0) watchLift(index)
        if (counting.mode == Mode.Descents) watchTurn(index)
        closeIfPaused()
    }

    /** Height smoothed against the noise of GPS; totals move only in steps of [HEIGHT_STEP]. */
    private fun climb(fix: Fix): Float {
        if (fix.alt.isNaN()) return smoothAlt
        smoothAlt = if (smoothAlt.isNaN()) fix.alt else smoothAlt + (fix.alt - smoothAlt) * (1f - 0.75f.pow(((fix.timeMs - altMs) / 1000f).coerceIn(1f, 30f)))
        altMs = fix.timeMs
        if (refAlt.isNaN()) refAlt = smoothAlt
        val change = smoothAlt - refAlt
        if (abs(change) >= HEIGHT_STEP) {
            if (change > 0) ascent += change else descent -= change
            refAlt = smoothAlt
        }
        return smoothAlt
    }

    private fun watchLift(index: Int) {
        val now = track[index]
        var from = index
        while (from > openFrom && now.timeMs - track[from - 1].timeMs <= LIFT_WINDOW_MS) from--
        val change = now.alt - track[from].alt
        if (change.isNaN()) return
        val long = now.timeMs - track[from].timeMs >= LIFT_WINDOW_MS * 3 / 4
        if (openKind != SegmentKind.Lift && long && change >= LIFT_CLIMB && now.speed < LIFT_MAX_SPEED) {
            if (from > openFrom + 1) close(from) else openFrom = -1
            openFrom = from
            openKind = SegmentKind.Lift
        } else if (openKind == SegmentKind.Lift && change <= -LIFT_LEAVE_DROP) {
            // The ride ended at the highest point of the window.
            val top = (from..index).maxByOrNull { track[it].alt } ?: index
            close(top)
            openFrom = top
            openKind = SegmentKind.Run
        }
    }

    /** Ways up too slow or too fast to look like a lift: pushed, ridden, or taken by a shuttle. */
    private fun watchTurn(index: Int) {
        if (openFrom < 0 || track[index].alt.isNaN()) {
            turnIndex = -1
            return
        }
        if (turnIndex < openFrom || track[turnIndex].alt.isNaN()) turnIndex = openFrom
        val turn = track[turnIndex].alt
        val now = track[index].alt
        if (openKind == SegmentKind.Lift) {
            if (now >= turn) turnIndex = index else if (turn - now >= TURN_DOWN) turn(index, SegmentKind.Run)
        } else {
            if (now <= turn) turnIndex = index else if (now - turn >= TURN_UP) turn(index, SegmentKind.Lift)
        }
    }

    private fun turn(index: Int, kind: SegmentKind) {
        val at = turnIndex
        close(at)
        openFrom = at
        openKind = kind
        turnIndex = index
    }

    /** Where the last ride came to rest: the braking to zero still belongs to it. */
    private fun stopIndex(): Int {
        if (lastMoveIndex < 0) return lastMoveIndex
        val rest = track.getOrNull(lastMoveIndex + 1) ?: return lastMoveIndex
        return if (rest.speed == 0f && rest.timeMs - track[lastMoveIndex].timeMs <= GAP_MS) lastMoveIndex + 1 else lastMoveIndex
    }

    private fun closeIfPaused() {
        if (openFrom < 0) return
        // A lift stands still now and then; that does not end the ride.
        val limit = if (openKind == SegmentKind.Lift) max(pauseMs, LIFT_STOP_MS) else pauseMs
        if (nowMs - lastMoveMs > limit) close(stopIndex())
    }

    private fun close(endIndex: Int) {
        val end = endIndex.coerceAtLeast(openFrom)
        if (openFrom >= 0 && end > openFrom) closed += measure(openFrom, end, openKind)
        openFrom = -1
    }

    private fun measure(from: Int, to: Int, kind: SegmentKind): Segment {
        var distance = 0.0
        var moving = 0L
        for (i in from + 1..to) {
            val a = track[i - 1]
            val b = track[i]
            val dt = b.timeMs - a.timeMs
            if (dt <= GAP_MS) {
                if (a.speed > 0f || b.speed > 0f) {
                    distance += (a.speed + b.speed) / 2.0 * dt / 1000.0
                    moving += dt
                }
            } else {
                // No speeds in between: the straight line is the least that was covered.
                distance += metresBetween(a.lat, a.lon, b.lat, b.lon)
                moving += dt
            }
        }
        val peak = peakIndex(from, to)
        val top = if (peak < 0) 0f else supported(peak, from, to)
        var start = if (peak < 0) from else peak
        while (start > from && track[start].speed > SPRINT_START) start--
        val drop = track[from].alt - track[to].alt
        val counted = when {
            kind == SegmentKind.Lift -> SegmentKind.Lift
            splits && !drop.isNaN() && drop < minDrop -> SegmentKind.Other
            distance < RUN_MIN_METRES -> SegmentKind.Other
            else -> SegmentKind.Run
        }
        return Segment(
            kind = counted,
            startIndex = from,
            endIndex = to,
            startMs = track[from].timeMs,
            endMs = track[to].timeMs,
            distance = distance,
            movingMs = moving,
            max = top,
            drop = if (drop.isNaN()) 0f else drop,
            sprintMs = if (peak < 0) 0 else track[peak].timeMs - track[start].timeMs,
            push = if (profile.pushes) pushOf(from, to) else 0f,
        )
    }

    private fun peakIndex(from: Int, to: Int): Int {
        var best = -1
        var bestSpeed = 0f
        for (i in from..to) {
            if (!track[i].trusted) continue
            val speed = supported(i, from, to)
            if (speed > bestSpeed) {
                bestSpeed = speed
                best = i
            }
        }
        return best
    }

    /** The speed at [i], but at most a little more than the faster of its neighbours. */
    private fun supported(i: Int, from: Int, to: Int): Float {
        val here = track[i]
        val left = track.getOrNull(i - 1)?.takeIf { i > from && here.timeMs - it.timeMs <= GAP_MS }?.speed
        val right = track.getOrNull(i + 1)?.takeIf { i < to && it.timeMs - here.timeMs <= GAP_MS }?.speed
        val neighbour = max(left ?: 0f, right ?: 0f)
        return if (here.speed - neighbour <= PEAK_TOLERANCE) here.speed else neighbour
    }

    private fun pushOf(from: Int, to: Int): Float {
        var best = 0f
        for (i in from..to) {
            var j = i + 1
            while (j <= to && track[j].timeMs - track[i].timeMs <= PUSH_WINDOW_MS) {
                if (track[j].trusted && track[i].trusted) best = max(best, supported(j, from, to) - track[i].speed)
                j++
            }
        }
        return best
    }

    fun summary(): Summary {
        val open = if (openFrom >= 0 && track.lastIndex > openFrom) measure(openFrom, track.lastIndex, openKind) else null
        val all = if (open == null) closed else closed + open
        val counted = all.filter { it.kind != SegmentKind.Lift }
        // A run in progress is shown from the start, before it is long enough to be kept.
        val current = open?.takeIf { it.kind != SegmentKind.Lift }?.copy(kind = SegmentKind.Run)
        val runs = closed.filter { it.kind == SegmentKind.Run } + listOfNotNull(current)
        return Summary(
            startMs = startMs,
            lastMs = nowMs,
            speed = live,
            max = counted.maxOfOrNull { it.max } ?: 0f,
            distance = counted.sumOf { it.distance },
            movingMs = counted.sumOf { it.movingMs },
            ascent = ascent,
            descent = descent,
            runs = runs,
            current = current,
            onLift = open?.kind == SegmentKind.Lift,
            stillMs = nowMs - realMoveMs,
            parts = all,
            laps = laps?.laps.orEmpty().toList(),
            sprints = sprints?.sprints.orEmpty().toList(),
        )
    }

    /** The session as kept: a last run too short to matter is dropped. */
    fun finished(endMs: Long = nowMs): Summary {
        nowMs = max(nowMs, endMs)
        if (openFrom >= 0) close(max(stopIndex(), openFrom))
        live = 0f
        return summary()
    }

    companion object {
        const val STILL_SPEED = 0.6f
        const val MAX_SPEED = 150f
        const val MAX_GAIN = 9f
        const val PENDING_MS = 4_000L
        const val STALE_MS = 6_000L
        const val LEFT_METRES = 30f
        const val REAL_SPEED = 1.5f
        const val GAP_MS = 5_000L
        const val ROUGH_METRES = 40f
        const val TRUST_METRES = 25f
        const val TRUST_SPEED = 2f
        const val PEAK_TOLERANCE = 1f
        const val HEIGHT_STEP = 5f
        const val LIFT_WINDOW_MS = 40_000L
        const val LIFT_CLIMB = 12f
        const val LIFT_LEAVE_DROP = 5f
        const val LIFT_MAX_SPEED = 13f
        const val LIFT_STOP_MS = 5 * 60_000L
        const val RUN_MIN_DROP = 15f
        const val SMALL_DROP = 8f
        const val TURN_UP = 20f
        const val TURN_DOWN = 8f
        const val DESCENT_PAUSE_MS = 90_000L
        const val RUN_MIN_METRES = 20.0
        const val SPRINT_START = 1.4f
        const val PUSH_WINDOW_MS = 2_500L

        fun replay(fixes: List<Fix>, profile: Profile, startMs: Long, endMs: Long, counting: Counting = Counting()): Pair<Summary, List<TrackPoint>> {
            val engine = SpeedEngine(profile, startMs, counting)
            fixes.forEach { engine.add(it) }
            return engine.finished(endMs) to engine.points
        }
    }
}
