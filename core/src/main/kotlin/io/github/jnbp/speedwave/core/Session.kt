package io.github.jnbp.speedwave.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Which device took the fixes. */
enum class Source { Phone, Watch, Both }

/** A recording: the fixes as received. Everything shown is worked out from them, so a better engine improves old sessions too. */
data class Session(
    val id: String,
    val startMs: Long,
    val endMs: Long,
    val profile: Profile,
    val source: Source,
    val fixes: List<Fix>,
    val counting: Counting = Counting(),
)

/** Two parts or two recordings of the same measurement as one. */
fun Session.with(other: Session): Session = copy(
    startMs = minOf(startMs, other.startMs),
    endMs = maxOf(endMs, other.endMs),
    source = if (source == other.source) source else Source.Both,
    fixes = mergeFixes(other.fixes, fixes),
)

/** Compact, compressed form of a session: about 5 to 8 bytes a fix, so years fit into Android's 25 MB backup. */
object SessionCodec {
    private const val MAGIC = 0x53575631 // SWV1

    fun encode(session: Session): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(GZIPOutputStream(bytes)).use { out ->
            out.writeInt(MAGIC)
            out.writeUTF(session.id)
            out.writeLong(session.startMs)
            out.writeLong(session.endMs)
            out.writeUTF(session.profile.id)
            out.writeByte(session.source.ordinal)
            out.writeInt(session.fixes.size)
            val writer = FixWriter(out, session.startMs)
            session.fixes.forEach(writer::write)
            // Behind the fixes, where earlier versions do not look.
            out.writeUTF(session.counting.encode())
        }
        return bytes.toByteArray()
    }

    fun decode(data: ByteArray): Session {
        DataInputStream(GZIPInputStream(ByteArrayInputStream(data)).buffered()).use { input ->
            if (input.readInt() != MAGIC) throw IOException("not a Speedwave session")
            val id = input.readUTF()
            val start = input.readLong()
            val end = input.readLong()
            val profile = Profile.of(input.readUTF())
            val source = Source.entries.getOrElse(input.readByte().toInt()) { Source.Phone }
            val count = input.readInt()
            if (count !in 0..5_000_000) throw IOException("bad size $count")
            val reader = FixReader(input, start)
            val fixes = List(count) { reader.read() }
            val counting = try {
                Counting.decode(input.readUTF())
            } catch (_: EOFException) {
                Counting()
            }
            return Session(id, start, end, profile, source, fixes, counting)
        }
    }

    /** The fixes of a running recording as appended to a file; a torn last one is dropped. */
    fun readOpenFixes(data: ByteArray, startMs: Long): List<Fix> {
        val input = DataInputStream(ByteArrayInputStream(data))
        val reader = FixReader(input, startMs)
        val fixes = ArrayList<Fix>()
        try {
            while (true) fixes += reader.read()
        } catch (_: EOFException) {
        }
        return fixes
    }
}

/** Writes fixes as differences to the one before; [after]: the last one already in the file. */
class FixWriter(private val out: DataOutputStream, startMs: Long, after: Fix? = null) {
    private var time = after?.timeMs ?: startMs
    private var lat = after?.let { (it.lat * 1e6).roundToLong() } ?: 0L
    private var lon = after?.let { (it.lon * 1e6).roundToLong() } ?: 0L
    private var speed = after?.let { scaled(it.speed, 100f) } ?: 0L
    private var alt = after?.let { scaled(it.alt, 10f) } ?: 0L

    fun write(fix: Fix) {
        val newLat = (fix.lat * 1e6).roundToLong()
        val newLon = (fix.lon * 1e6).roundToLong()
        val newSpeed = scaled(fix.speed, 100f)
        val newAlt = scaled(fix.alt, 10f)
        put(fix.timeMs - time)
        put(newLat - lat)
        put(newLon - lon)
        put(newSpeed - speed)
        put(newAlt - alt)
        put(scaled(fix.speedAcc, 100f))
        put(scaled(fix.accuracy, 10f))
        time = fix.timeMs
        lat = newLat
        lon = newLon
        speed = newSpeed
        alt = newAlt
    }

    private fun scaled(value: Float, by: Float): Long = if (value.isNaN()) UNKNOWN else (value * by).roundToInt().toLong()

    private fun put(value: Long) {
        var rest = (value shl 1) xor (value shr 63)
        while (rest and 0x7FL.inv() != 0L) {
            out.writeByte(((rest and 0x7F) or 0x80).toInt())
            rest = rest ushr 7
        }
        out.writeByte(rest.toInt())
    }

    companion object {
        const val UNKNOWN = -1_000_000L
    }
}

class FixReader(private val input: DataInputStream, startMs: Long) {
    private var time = startMs
    private var lat = 0L
    private var lon = 0L
    private var speed = 0L
    private var alt = 0L

    fun read(): Fix {
        time += get()
        lat += get()
        lon += get()
        speed += get()
        alt += get()
        val speedAcc = get()
        val accuracy = get()
        return Fix(time, lat / 1e6, lon / 1e6, real(speed, 100f), real(speedAcc, 100f), real(alt, 10f), real(accuracy, 10f))
    }

    private fun real(value: Long, by: Float): Float = if (value == FixWriter.UNKNOWN) Float.NaN else value / by

    private fun get(): Long {
        var result = 0L
        var shift = 0
        while (true) {
            val byte = input.readUnsignedByte().toLong()
            result = result or ((byte and 0x7F) shl shift)
            if (byte and 0x80 == 0L) break
            shift += 7
            if (shift > 63) throw IOException("bad number")
        }
        return (result ushr 1) xor -(result and 1)
    }
}

/**
 * One track out of two, when phone and watch both measured. The device with the better reported
 * speed accuracy leads throughout; the other only fills gaps. Distances are never added up.
 */
fun mergeFixes(a: List<Fix>, b: List<Fix>, gapMs: Long = 4_000): List<Fix> {
    if (a.isEmpty()) return b
    if (b.isEmpty()) return a
    val aLeads = quality(a) <= quality(b)
    val lead = if (aLeads) a else b
    val other = if (aLeads) b else a
    val merged = ArrayList<Fix>(lead.size)
    var next = 0
    fun fill(from: Long, to: Long) {
        while (next < other.size && other[next].timeMs <= from) next++
        while (next < other.size && other[next].timeMs < to) merged += other[next++]
    }
    fill(Long.MIN_VALUE, lead.first().timeMs - gapMs / 2)
    for ((i, fix) in lead.withIndex()) {
        if (i > 0 && fix.timeMs - lead[i - 1].timeMs > gapMs) fill(lead[i - 1].timeMs + gapMs / 4, fix.timeMs - gapMs / 4)
        merged += fix
    }
    fill(lead.last().timeMs + gapMs / 4, Long.MAX_VALUE)
    return merged
}

private fun quality(fixes: List<Fix>): Float {
    val known = fixes.map { if (it.speedAcc.isNaN()) 3f else it.speedAcc }.sorted()
    return known[known.size / 2]
}
