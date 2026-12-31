package io.github.jnbp.speedwave.shared

import android.content.Context
import android.util.Log
import io.github.jnbp.speedwave.core.Counting
import io.github.jnbp.speedwave.core.Curve
import io.github.jnbp.speedwave.core.DemoRide
import io.github.jnbp.speedwave.core.Profile
import io.github.jnbp.speedwave.core.Session
import io.github.jnbp.speedwave.core.SessionCodec
import io.github.jnbp.speedwave.core.Settings
import io.github.jnbp.speedwave.core.Source
import io.github.jnbp.speedwave.core.SpeedEngine
import io.github.jnbp.speedwave.core.Summary
import io.github.jnbp.speedwave.core.with
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/** One line of the history, worked out once and kept in the cache. */
data class Entry(
    val id: String,
    val startMs: Long,
    val endMs: Long,
    val profile: Profile,
    val source: Source,
    val max: Float,
    val averageMoving: Float,
    val distance: Double,
    val runs: Int,
    /** Speeds of the fastest run, for the small chart. */
    val shape: List<Float>,
    val descent: Float,
    val movingMs: Long,
    val counting: Counting,
)

/** A session with everything worked out for its page. */
class Result(val session: Session, val summary: Summary, val engine: SpeedEngine)

/** Settings and finished sessions, as files that Android's backup takes along. */
object Store {
    private lateinit var sessions: File
    private lateinit var asides: File
    private lateinit var settingsFile: File
    private lateinit var indexFile: File
    private lateinit var goneFile: File

    /** Ids of measurements that are over and of deleted ones: late news about them must not bring them back. */
    private val ended = LinkedHashSet<String>()
    private val deleted = LinkedHashSet<String>()
    private val lock = Any()

    private val settingsFlow = MutableStateFlow(Settings())
    private val historyFlow = MutableStateFlow<List<Entry>?>(null)

    val settings: StateFlow<Settings> = settingsFlow

    /** Newest first; null while loading. */
    val history: StateFlow<List<Entry>?> = historyFlow

    internal fun open(context: Context) {
        sessions = File(context.filesDir, "sessions").apply { mkdirs() }
        asides = File(context.noBackupFilesDir, "asides").apply { mkdirs() }
        settingsFile = File(context.filesDir, "settings.txt")
        // In the cache: a restored backup or a better engine works the lines out anew.
        indexFile = File(context.cacheDir, "history-$INDEX_VERSION.txt")
        goneFile = File(context.noBackupFilesDir, "gone.txt")
        runCatching {
            goneFile.readLines().forEach { if (it.startsWith("D")) deleted += it.drop(1) else ended += it.drop(1) }
        }
        settingsFlow.value = runCatching { Settings.decode(settingsFile.readText()) }.getOrDefault(Settings())
        Speedwave.scope.launch(Dispatchers.IO) { loadHistory() }
    }

    fun change(key: String, value: String) {
        update { it.with(key, value, System.currentTimeMillis()) }
        Link.sendSettings(settings.value)
    }

    /** Takes over newer values of the other device; answers when it lacks some of ours. */
    internal fun merge(theirs: Settings) {
        update { it.merge(theirs) }
        if (settings.value != theirs) Link.sendSettings(settings.value)
    }

    private fun update(change: (Settings) -> Settings) {
        synchronized(lock) {
            val before = settingsFlow.value
            val after = change(before)
            if (after == before) return
            writeSafely(settingsFile, after.encode().toByteArray())
            settingsFlow.value = after
        }
        Speedwave.device.surfaces(Speedwave.app)
    }

    /** Whether a measurement is over, on whichever device it was stopped. */
    fun isEnded(id: String): Boolean = synchronized(lock) { id in ended || id in deleted } || has(id)

    internal fun markEnded(id: String) = synchronized(lock) { if (ended.add(id)) writeGone() }

    private fun writeGone() {
        while (ended.size > GONE_KEPT) ended.remove(ended.first())
        while (deleted.size > GONE_KEPT) deleted.remove(deleted.first())
        runCatching { writeSafely(goneFile, (ended.map { "E$it" } + deleted.map { "D$it" }).joinToString("\n").toByteArray()) }
    }

    /** What this device measured of a session that the other one goes on with; joined to it once that is over. */
    internal fun setAside(session: Session) = synchronized(lock) {
        val file = File(asides, file(session.id).name)
        val before = if (file.exists()) runCatching { SessionCodec.decode(file.readBytes()) }.getOrNull() else null
        writeSafely(file, SessionCodec.encode(if (before == null) session else session.with(before)))
    }

    /** The part laid aside, to go on from it here. */
    internal fun takeAside(id: String): Session? = synchronized(lock) {
        val file = File(asides, file(id).name)
        if (!file.exists()) return null
        // Whoever takes it writes it anew before anything else happens.
        runCatching { SessionCodec.decode(file.readBytes()) }.getOrNull()
    }

    /** Keeps a session; one the other device recorded at the same time becomes one with it. Null: it was deleted. */
    internal fun save(session: Session): Session? {
        val aside = File(asides, file(session.id).name)
        var joinedAside = false
        val kept = synchronized(lock) {
            if (session.id in deleted) {
                aside.delete()
                return null
            }
            val file = file(session.id)
            val existing = if (file.exists()) runCatching { SessionCodec.decode(file.readBytes()) }.getOrNull() else null
            var joined = when {
                existing == null -> session
                existing.source == session.source || existing.source == Source.Both -> if (session.fixes.size > existing.fixes.size) session else existing
                session.source == Source.Both -> session
                else -> session.with(existing)
            }
            if (aside.exists()) {
                runCatching { SessionCodec.decode(aside.readBytes()) }.getOrNull()?.let { part ->
                    // The other device may lack the first part, or some of it.
                    val whole = joined.with(part)
                    joinedAside = whole.fixes.size > joined.fixes.size && session.source != Speedwave.device.source
                    joined = whole
                }
            }
            writeSafely(file, SessionCodec.encode(joined))
            aside.delete()
            joined
        }
        // The other device does not have the first part yet.
        if (joinedAside) Link.sendSession(kept)
        val entry = entryOf(kept)
        synchronized(lock) { setHistory(historyFlow.value.orEmpty().filter { it.id != entry.id } + entry) }
        Speedwave.device.surfaces(Speedwave.app)
        return kept
    }

    /** The best of today, else of the last 7 days, with what to call it. Older ones are history, not news. */
    fun recent(entries: List<Entry>? = history.value, nowMs: Long = System.currentTimeMillis()): Pair<Int, Entry>? {
        val zone = java.time.ZoneId.systemDefault()
        val midnight = java.time.Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
        val all = entries.orEmpty()
        all.filter { it.startMs >= midnight }.maxByOrNull { it.max }?.let { return R.string.recent_today to it }
        return all.filter { it.startMs >= nowMs - 7 * 24 * 3_600_000L }.maxByOrNull { it.max }?.let { R.string.recent_week to it }
    }

    /** The best speed of all rides before the one with [sessionId], in m/s; with a sport chosen, of its rides alone. 0: there is none. */
    fun record(profile: Profile, sessionId: String): Float =
        history.value.orEmpty().filter { (profile == Profile.None || it.profile == profile) && it.id != sessionId && !it.id.startsWith(DemoRide.ID_PREFIX) }.maxOfOrNull { it.max } ?: 0f

    fun has(id: String): Boolean = file(id).exists()

    suspend fun load(id: String): Result? = withContext(Dispatchers.IO) {
        val session = runCatching { SessionCodec.decode(file(id).readBytes()) }.getOrNull() ?: return@withContext null
        resultOf(session)
    }

    fun delete(id: String) {
        remove(id)
        Link.sendDeleted(id)
    }

    internal fun remove(id: String) {
        synchronized(lock) {
            file(id).delete()
            if (deleted.add(id)) writeGone()
            setHistory(historyFlow.value.orEmpty().filter { it.id != id })
        }
        Speedwave.device.surfaces(Speedwave.app)
    }

    private fun file(id: String): File {
        require(id.matches(Regex("[a-z0-9-]{1,40}"))) { "bad id" }
        return File(sessions, "$id.swv")
    }

    private fun setHistory(entries: List<Entry>) {
        val sorted = entries.sortedByDescending { it.startMs }
        historyFlow.value = sorted
        runCatching { writeSafely(indexFile, sorted.joinToString("\n", transform = ::line).toByteArray()) }
    }

    private fun loadHistory() {
        // The other device never brought the rest: better a part than nothing.
        asides.listFiles().orEmpty().filter { it.extension == "swv" && System.currentTimeMillis() - it.lastModified() > ASIDE_MS }.forEach {
            val target = File(sessions, it.name)
            if (target.exists()) it.delete() else it.renameTo(target)
        }
        val cached = runCatching { indexFile.readLines().mapNotNull(::entry) }.getOrDefault(emptyList()).associateBy { it.id }
        val found = sessions.listFiles().orEmpty().filter { it.extension == "swv" }.mapNotNull { file ->
            cached[file.nameWithoutExtension] ?: runCatching { entryOf(SessionCodec.decode(file.readBytes())) }
                .onFailure { Log.w(TAG, "cannot read ${file.name}", it) }.getOrNull()
        }
        synchronized(lock) {
            // A session saved while this was reading stays.
            val since = historyFlow.value.orEmpty()
            setHistory(found.filter { e -> since.none { it.id == e.id } } + since)
        }
    }

    private fun resultOf(session: Session): Result {
        val engine = SpeedEngine(session.profile, session.startMs, session.counting)
        session.fixes.forEach { engine.add(it) }
        return Result(session, engine.finished(session.endMs), engine)
    }

    private fun entryOf(session: Session): Entry {
        val result = resultOf(session)
        val summary = result.summary
        val shape = summary.fastest?.let { Curve.of(result.engine.points, it, 0, 48).speeds.toList() }.orEmpty()
        return Entry(
            session.id, session.startMs, session.endMs, session.profile, session.source,
            summary.max, summary.averageMoving, summary.distance, summary.runs.size, shape,
            if (session.profile.lifts || session.counting.mode == io.github.jnbp.speedwave.core.Mode.Descents) summary.runDrop else summary.descent, summary.movingMs, session.counting,
        )
    }

    private fun line(e: Entry) = listOf(
        e.id, e.startMs, e.endMs, e.profile.id, e.source.name, e.max, e.averageMoving, e.distance, e.runs,
        e.shape.joinToString(",") { (it * 100).roundToInt().toString() }, e.descent, e.movingMs, e.counting.encode(),
    ).joinToString("\t")

    private fun entry(line: String): Entry? = runCatching {
        val p = line.split('\t')
        Entry(
            p[0], p[1].toLong(), p[2].toLong(), Profile.of(p[3]), Source.valueOf(p[4]), p[5].toFloat(), p[6].toFloat(),
            p[7].toDouble(), p[8].toInt(), p[9].split(',').filter { it.isNotEmpty() }.map { it.toInt() / 100f },
            p[10].toFloat(), p[11].toLong(), Counting.decode(p[12]),
        )
    }.getOrNull()

    private fun writeSafely(file: File, data: ByteArray) {
        val fresh = File(file.path + ".new")
        fresh.writeBytes(data)
        if (!fresh.renameTo(file)) file.writeBytes(data)
    }

    private const val INDEX_VERSION = 3
    private const val GONE_KEPT = 300
    private const val ASIDE_MS = 2 * 24 * 3_600_000L
}
