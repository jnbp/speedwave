package io.github.jnbp.speedwave.core

import java.io.DataInputStream
import java.io.DataOutputStream

/** A way up or down, for the picture of the descents: heights in metres, [max] in m/s. */
data class Leg(val up: Boolean, val from: Float, val to: Float, val max: Float)

/** What the modes count, small enough to be sent once a second. */
data class Tally(
    /** Metres down on the runs alone. */
    val drop: Float = 0f,
    /** The latest ways up and down, the one going on last. */
    val legs: List<Leg> = emptyList(),
    val laps: Int = 0,
    /** Start of the lap going on; 0: the line is not known yet. */
    val lapStartMs: Long = 0,
    val lastLapMs: Long = 0,
    val bestLapMs: Long = 0,
    /** Behind (positive) or ahead of the best lap at this point; [UNKNOWN] while there is nothing to compare. */
    val deltaMs: Long = UNKNOWN,
    /** Where the lap going on begins in the trail. */
    val lapInTrail: Int = 0,
    val sprints: Int = 0,
    /** Start of the attempt going on; 0: none. */
    val sprintStartMs: Long = 0,
    val lastSprintMs: Long = 0,
    val bestSprintMs: Long = 0,
    /** Speeds of the best and of the last attempt (the one going on, if there is one). */
    val bestSprint: Curve? = null,
    val lastSprint: Curve? = null,
) {
    internal fun write(out: DataOutputStream) {
        out.writeFloat(drop)
        out.writeByte(legs.size)
        legs.forEach {
            out.writeBoolean(it.up)
            out.writeFloat(it.from)
            out.writeFloat(it.to)
            out.writeFloat(it.max)
        }
        out.writeInt(laps)
        out.writeLong(lapStartMs)
        out.writeLong(lastLapMs)
        out.writeLong(bestLapMs)
        out.writeLong(deltaMs)
        out.writeInt(lapInTrail)
        out.writeInt(sprints)
        out.writeLong(sprintStartMs)
        out.writeLong(lastSprintMs)
        out.writeLong(bestSprintMs)
        LiveState.write(out, bestSprint)
        LiveState.write(out, lastSprint)
    }

    companion object {
        const val UNKNOWN = Long.MIN_VALUE
        private const val LEGS = 6

        internal fun read(input: DataInputStream) = Tally(
            drop = input.readFloat(),
            legs = List(input.readByte().toInt().coerceIn(0, 50)) { Leg(input.readBoolean(), input.readFloat(), input.readFloat(), input.readFloat()) },
            laps = input.readInt(),
            lapStartMs = input.readLong(),
            lastLapMs = input.readLong(),
            bestLapMs = input.readLong(),
            deltaMs = input.readLong(),
            lapInTrail = input.readInt(),
            sprints = input.readInt(),
            sprintStartMs = input.readLong(),
            lastSprintMs = input.readLong(),
            bestSprintMs = input.readLong(),
            bestSprint = LiveState.read(input),
            lastSprint = LiveState.read(input),
        )

        internal fun of(engine: SpeedEngine, summary: Summary, nowMs: Long): Tally {
            val points = engine.points
            return when (engine.counting.mode) {
                Mode.All -> Tally()
                Mode.Descents -> Tally(
                    drop = summary.runDrop,
                    legs = summary.parts.filter { it.kind != SegmentKind.Other || it === summary.parts.last() }
                        .map { Leg(it.kind == SegmentKind.Lift, points[it.startIndex].alt, points[it.endIndex].alt, it.max) }
                        .filter { it.from.isFinite() && it.to.isFinite() }.takeLast(LEGS),
                )
                Mode.Laps -> {
                    val laps = engine.laps
                    val last = summary.laps.lastOrNull()
                    if (laps == null || last == null) Tally() else Tally(
                        laps = summary.laps.size,
                        lapStartMs = laps.lapStartMs,
                        lastLapMs = last.ms,
                        bestLapMs = summary.bestLap?.ms ?: 0,
                        deltaMs = laps.deltaMs(nowMs) ?: UNKNOWN,
                        lapInTrail = (last.endIndex - last.startIndex + 1).let { count ->
                            val step = (count + LiveState.TRAIL / 2 - 1) / (LiveState.TRAIL / 2)
                            (count - 1) / step + 1
                        },
                    )
                }
                Mode.Sprint -> {
                    val going = engine.sprints?.startIndex ?: -1
                    fun curve(from: Int, to: Int) = Curve.of(points, segment(points, from, to), 0, 40)
                    val last = summary.sprints.lastOrNull()
                    Tally(
                        sprints = summary.sprints.size,
                        sprintStartMs = if (going >= 0) points[going].timeMs else 0,
                        lastSprintMs = last?.ms ?: 0,
                        bestSprintMs = summary.bestSprint?.ms ?: 0,
                        bestSprint = summary.bestSprint?.let { curve(it.startIndex, it.endIndex) },
                        lastSprint = if (going >= 0 && points.lastIndex > going) curve(going, points.lastIndex) else last?.let { curve(it.startIndex, it.endIndex) },
                    )
                }
            }
        }

        private fun segment(points: List<TrackPoint>, from: Int, to: Int) = Segment(
            SegmentKind.Run, from, to, points[from].timeMs, points[to].timeMs, 0.0, 0, (from..to).maxOf { points[it].speed }, 0f, 0, 0f,
        )
    }
}
