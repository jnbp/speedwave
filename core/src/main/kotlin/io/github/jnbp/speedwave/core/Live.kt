package io.github.jnbp.speedwave.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import kotlin.math.roundToInt

/** Speeds of one run at even steps, for the charts. [seconds]: how long the run took (so far). */
class Curve(val speeds: FloatArray, val seconds: Float, val max: Float, val number: Int) {
    companion object {
        fun of(points: List<TrackPoint>, segment: Segment, number: Int, size: Int = 90): Curve {
            val duration = (segment.endMs - segment.startMs).coerceAtLeast(1)
            val steps = size.coerceAtMost((duration / 1000).toInt() + 1).coerceAtLeast(2)
            val speeds = FloatArray(steps)
            var i = segment.startIndex
            for (step in 0 until steps) {
                val at = segment.startMs + duration * step / (steps - 1)
                while (i < segment.endIndex && points[i + 1].timeMs <= at) i++
                val a = points[i]
                val b = points[(i + 1).coerceAtMost(segment.endIndex)]
                val share = if (b.timeMs > a.timeMs) ((at - a.timeMs).toFloat() / (b.timeMs - a.timeMs)).coerceIn(0f, 1f) else 0f
                speeds[step] = (a.speed + (b.speed - a.speed) * share).coerceAtMost(segment.max.coerceAtLeast(0.1f))
            }
            return Curve(speeds, duration / 1000f, segment.max, number)
        }
    }
}

/** Everything a screen needs of a running measurement; sent to the other device once a second. */
class LiveState(
    val sessionId: String,
    val source: Source,
    val profile: Profile,
    val startMs: Long,
    val sentMs: Long,
    val speed: Float,
    val max: Float,
    val averageMoving: Float,
    val averageTotal: Float,
    val distance: Double,
    val movingMs: Long,
    val descent: Float,
    val runNumber: Int,
    val onLift: Boolean,
    val hasFix: Boolean,
    val askStop: Boolean,
    val current: Curve?,
    val best: Curve?,
    /** The last stretch of the way, lat and lon in turn. */
    val trail: DoubleArray,
    /** When the measurement ends by itself; 0: it does not. */
    val endsMs: Long = 0,
    val counting: Counting = Counting(),
    /** What the mode counts; empty where nothing has been counted yet. */
    val tally: Tally = Tally(),
) {
    /**
     * Both devices measure the same ride: the values of the one that got more of it, the higher
     * maximum, and the speed of the own receiver as long as it has reception.
     */
    fun joined(other: LiveState): LiveState {
        val lead = if (other.movingMs > movingMs) other else this
        val now = if (hasFix || !other.hasFix) this else other
        return LiveState(
            sessionId, source, profile, minOf(startMs, other.startMs), sentMs, now.speed, maxOf(max, other.max),
            lead.averageMoving, lead.averageTotal, lead.distance, lead.movingMs, lead.descent, lead.runNumber, lead.onLift,
            now.hasFix, askStop, lead.current, lead.best, lead.trail, endsMs,
            counting, lead.tally,
        )
    }

    fun elapsedMs(nowMs: Long): Long = (nowMs - startMs).coerceAtLeast(0)

    fun encode(): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeByte(VERSION)
            out.writeUTF(sessionId)
            out.writeByte(source.ordinal)
            out.writeUTF(profile.id)
            out.writeLong(startMs)
            out.writeLong(sentMs)
            out.writeFloat(speed)
            out.writeFloat(max)
            out.writeFloat(averageMoving)
            out.writeFloat(averageTotal)
            out.writeDouble(distance)
            out.writeLong(movingMs)
            out.writeFloat(descent)
            out.writeInt(runNumber)
            out.writeBoolean(onLift)
            out.writeBoolean(hasFix)
            out.writeBoolean(askStop)
            write(out, current)
            write(out, best)
            out.writeInt(trail.size)
            trail.forEach { out.writeFloat(it.toFloat()) }
            out.writeLong(endsMs)
            out.writeUTF(counting.encode())
            tally.write(out)
        }
        return bytes.toByteArray()
    }

    companion object {
        private const val VERSION = 3

        /** Null for a message of another version of the app. */
        fun decode(data: ByteArray): LiveState? = try {
            DataInputStream(ByteArrayInputStream(data)).use { input ->
                if (input.readByte().toInt() != VERSION) null else LiveState(
                    sessionId = input.readUTF(),
                    source = Source.entries[input.readByte().toInt()],
                    profile = Profile.of(input.readUTF()),
                    startMs = input.readLong(),
                    sentMs = input.readLong(),
                    speed = input.readFloat(),
                    max = input.readFloat(),
                    averageMoving = input.readFloat(),
                    averageTotal = input.readFloat(),
                    distance = input.readDouble(),
                    movingMs = input.readLong(),
                    descent = input.readFloat(),
                    runNumber = input.readInt(),
                    onLift = input.readBoolean(),
                    hasFix = input.readBoolean(),
                    askStop = input.readBoolean(),
                    current = read(input),
                    best = read(input),
                    trail = DoubleArray(input.readInt().coerceIn(0, 2_000)) { input.readFloat().toDouble() },
                    endsMs = input.readLong(),
                    counting = Counting.decode(input.readUTF()),
                    tally = Tally.read(input),
                )
            }
        } catch (_: Exception) {
            null
        }

        internal fun write(out: DataOutputStream, curve: Curve?) {
            out.writeInt(curve?.speeds?.size ?: 0)
            if (curve == null) return
            out.writeFloat(curve.seconds)
            out.writeFloat(curve.max)
            out.writeInt(curve.number)
            curve.speeds.forEach { out.writeShort((it * 100).roundToInt().coerceIn(0, 32_000)) }
        }

        internal fun read(input: DataInputStream): Curve? {
            val size = input.readInt()
            if (size !in 1..2_000) return null
            val seconds = input.readFloat()
            val max = input.readFloat()
            val number = input.readInt()
            return Curve(FloatArray(size) { input.readShort() / 100f }, seconds, max, number)
        }

        fun of(id: String, source: Source, engine: SpeedEngine, nowMs: Long, askStop: Boolean, endsMs: Long = 0, staleMs: Long = SpeedEngine.STALE_MS): LiveState {
            val summary = engine.summary()
            val points = engine.points
            val current = summary.current
            val best = summary.runs.filter { it !== current }.maxByOrNull { it.max }
            val laps = engine.laps?.takeIf { it.lineIndex >= 0 }
            val kept = if (laps == null) thinned(points, 0, points.lastIndex, TRAIL) else {
                // The lap before and the one going on.
                val before = summary.laps.last()
                val old = thinned(points, before.startIndex, before.endIndex, TRAIL / 2)
                old + thinned(points, laps.lapStartIndex, points.lastIndex, TRAIL / 2)
            }
            val trail = DoubleArray(kept.size * 2) { if (it % 2 == 0) kept[it / 2].lat else kept[it / 2].lon }
            return LiveState(
                sessionId = id,
                source = source,
                profile = engine.profile,
                startMs = summary.startMs,
                sentMs = nowMs,
                speed = summary.speed,
                max = summary.max,
                averageMoving = summary.averageMoving,
                averageTotal = summary.averageTotal,
                distance = summary.distance,
                movingMs = summary.movingMs,
                descent = summary.descent,
                runNumber = summary.runs.size.coerceAtLeast(1),
                onLift = summary.onLift,
                hasFix = points.isNotEmpty() && nowMs - points.last().timeMs < staleMs,
                askStop = askStop,
                current = current?.let { Curve.of(points, it, summary.runs.size) },
                best = best?.let { Curve.of(points, it, summary.runs.indexOf(it) + 1) },
                trail = trail,
                endsMs = endsMs,
                counting = engine.counting,
                tally = Tally.of(engine, summary, nowMs),
            )
        }

        /** At most [size] of the points from [from] to [to], the last one among them. */
        private fun thinned(points: List<TrackPoint>, from: Int, to: Int, size: Int): List<TrackPoint> {
            val count = to - from + 1
            if (count <= 0) return emptyList()
            val step = (count + size - 1) / size
            return (from..to).filter { (to - it) % step == 0 }.map { points[it] }
        }

        internal const val TRAIL = 240
    }
}
