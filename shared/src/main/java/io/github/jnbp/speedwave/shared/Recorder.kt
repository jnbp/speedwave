package io.github.jnbp.speedwave.shared

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.util.Log
import androidx.core.content.ContextCompat
import io.github.jnbp.speedwave.core.DemoRide
import io.github.jnbp.speedwave.core.Fix
import io.github.jnbp.speedwave.core.FixWriter
import io.github.jnbp.speedwave.core.LiveState
import io.github.jnbp.speedwave.core.Profile
import io.github.jnbp.speedwave.core.Session
import io.github.jnbp.speedwave.core.SessionCodec
import io.github.jnbp.speedwave.core.Source
import io.github.jnbp.speedwave.core.SpeedEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.random.Random

/**
 * The measurement. One at a time on this device; [mirror] is the one running on the other
 * device. All changes run on the thread of [RecordingService].
 */
object Recorder {
    private class Run(var id: String, val startMs: Long, val engine: SpeedEngine, val fixes: ArrayList<Fix>, val writer: FixWriter, val out: DataOutputStream, val files: OpenFiles) {
        /** Standing still counts from here at the earliest: the start, or the last "Keep measuring". */
        var countFromMs = startMs
        var stillFromMs = startMs
        var askedMs = 0L
        var lastFixMs = startMs
        var surfacesMs = 0L

        /** Ends by itself then; 0: open end. */
        var endsMs = 0L
        var endAnnounced = false
        val asking get() = askedMs > 0 || endAnnounced
        var surfacesMax = 0f
    }

    /** A measurement as it is written while it runs, one pair of files each. */
    private class OpenFiles(name: String) {
        val meta = File(folder(), "$name.open")
        val fixes = File(folder(), "$name.fixes")

        /** [endMs]: stopped, and only not yet in the history. */
        fun note(id: String, startMs: Long, profile: Profile, endMs: Long? = null, endsMs: Long = 0) =
            meta.writeText("$id\t$startMs\t${profile.id}\t${endMs ?: ""}\t$endsMs")

        fun delete() {
            meta.delete()
            fixes.delete()
        }
    }

    private val lock = Any()
    @Volatile private var run: Run? = null
    private val ownFlow = MutableStateFlow<LiveState?>(null)
    private val mirrorFlow = MutableStateFlow<LiveState?>(null)
    @Volatile private var mirrorSeenMs = 0L
    @Volatile private var mirrorMovedMs = 0L

    /** Files being put into the history right now. */
    private val keeping = HashSet<String>()

    /** The session just finished, for the app to open its page. */
    val finished = MutableStateFlow<String?>(null)

    val own: StateFlow<LiveState?> = ownFlow
    val mirror: StateFlow<LiveState?> = mirrorFlow

    /** What the screens show: the own measurement (with what the other device adds to it), else that of the other device. */
    val shown: StateFlow<LiveState?> = combine(ownFlow, mirrorFlow) { own, mirror ->
        when {
            own == null -> mirror
            mirror != null && mirror.sessionId == own.sessionId && System.currentTimeMillis() - mirrorSeenMs < FRESH_MS -> own.joined(mirror)
            else -> own
        }
    }.stateIn(Speedwave.scope, SharingStarted.Eagerly, null)

    /** Screens showing the measurement right now; without any the values are worked out less often. */
    @Volatile var viewers = 0

    val running: Boolean get() = run != null

    /** The self-test: the fixes come from [DemoRide], the receiver stays off. */
    internal val demo: Boolean get() = run?.id?.startsWith(DemoRide.ID_PREFIX) == true

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** The receiver is switched off in the settings of this device: then there is nothing to wait for. */
    fun gpsOff(context: Context): Boolean = !demo &&
        !context.getSystemService(LocationManager::class.java).let { it.isLocationEnabled && it.isProviderEnabled(LocationManager.GPS_PROVIDER) }

    /** Starts measuring here, for [minutes] (0: open end; the self-test always runs through). Only from a visible screen: Android gives a service no location otherwise. */
    fun start(context: Context, joinId: String? = null, demo: Boolean = false, minutes: Int = Store.settings.value.limitMinutes) {
        // The other device rides only a made-up ride: nothing to measure here.
        if (!hasPermission(context) || joinId != null && (Store.isEnded(joinId) || joinId.startsWith(DemoRide.ID_PREFIX))) return
        synchronized(lock) {
            if (run != null) return
            val now = System.currentTimeMillis()
            val own = now.toString(36) + "-" + Random.nextInt(36 * 36 * 36).toString(36)
            begin(
                joinId ?: if (demo) DemoRide.ID_PREFIX + own else own, now,
                if (demo) Profile.Skateboard else Store.settings.value.profile, emptyList(),
                endsMs = if (demo || minutes <= 0) 0 else now + minutes * 60_000L,
            )
        }
        finished.value = null
        launchService(context)
    }

    private fun launchService(context: Context) {
        if (!RecordingService.launch(context)) stop()
        Link.pokeLive()
        Speedwave.device.surfaces(Speedwave.app)
    }

    private fun begin(id: String, startMs: Long, profile: Profile, before: List<Fix>, files: OpenFiles = OpenFiles(System.currentTimeMillis().toString(36)), endsMs: Long = 0) {
        // What was there is written anew beside the old file, so nothing is lost if this is cut off.
        val fresh = File(files.fixes.path + ".new")
        FileOutputStream(fresh).buffered().let(::DataOutputStream).use { out ->
            val writer = FixWriter(out, startMs)
            before.forEach(writer::write)
        }
        fresh.renameTo(files.fixes)
        files.note(id, startMs, profile, endsMs = endsMs)
        val out = DataOutputStream(FileOutputStream(files.fixes, true).buffered())
        val writer = FixWriter(out, startMs, before.lastOrNull())
        val engine = SpeedEngine(profile, startMs)
        before.forEach { engine.add(it) }
        run = Run(id, startMs, engine, ArrayList(before), writer, out, files).also { it.endsMs = endsMs }
        ownFlow.value = LiveState.of(id, Speedwave.device.source, engine, System.currentTimeMillis(), false, endsMs)
    }

    /** Stops what is running, here and on the other device. */
    fun stop() {
        val now = System.currentTimeMillis()
        val own = finish(now)
        if (own != null) {
            Link.sendStop(own.id, own.endMs)
            clearMirror(own.id)
            return
        }
        // Only the other device measures. Out of reach it stops as soon as the two meet again.
        mirror.value?.let {
            Store.markEnded(it.sessionId)
            Link.sendStop(it.sessionId, now)
            clearMirror(it.sessionId)
        }
    }

    /** Ends the own measurement as of [atMs]; null when there was none. */
    private fun finish(atMs: Long, only: String? = null): Session? {
        val (session, files) = synchronized(lock) {
            val current = run ?: return null
            if (only != null && current.id != only) return null
            run = null
            runCatching { current.out.close() }
            ownFlow.value = null
            val end = (if (current.askedMs > 0) minOf(atMs, current.stillFromMs + REST_MS) else atMs).coerceAtLeast(current.startMs)
            runCatching { current.files.note(current.id, current.startMs, current.engine.profile, end) }
            keeping += current.files.meta.name
            // Standing about after the last ride is no part of it.
            val fixes = current.fixes.filter { it.timeMs <= end }
            Session(current.id, current.startMs, end, current.engine.profile, Speedwave.device.source, fixes) to current.files
        }
        Store.markEnded(session.id)
        RecordingService.halt(Speedwave.app)
        Notices.clearAsk(Speedwave.app)
        Speedwave.scope.launch { keep(session, files) }
        return session
    }

    /** Stopped on the other device at [atMs]. */
    internal fun stopFromOther(id: String, atMs: Long) {
        Store.markEnded(id)
        finish(minOf(atMs, System.currentTimeMillis()), only = id)
        clearMirror(id)
    }

    private fun keep(session: Session, files: OpenFiles) {
        try {
            // Pressed by accident, or never any reception: nothing worth a line in the history.
            val kept = if (session.fixes.size >= MIN_FIXES) Store.save(session) else null
            if (kept != null) {
                Link.sendSession(kept)
                if (!running) finished.value = kept.id
            }
            files.delete()
        } finally {
            synchronized(lock) { keeping -= files.meta.name }
        }
        Speedwave.device.surfaces(Speedwave.app)
    }

    internal fun onFix(fix: Fix) {
        synchronized(lock) {
            val current = run ?: return
            if (fix.timeMs <= current.lastFixMs) return
            current.lastFixMs = fix.timeMs
            current.fixes += fix
            current.engine.add(fix)
            runCatching { current.writer.write(fix) }
        }
    }

    internal fun demoFix(nowMs: Long) {
        val startMs = run?.startMs ?: return
        onFix(DemoRide.fix(startMs, nowMs - startMs))
    }

    /** Once a second while measuring. Returns the state when it was worked out. */
    internal fun onTick(nowMs: Long): LiveState? {
        var stopNow = false
        var moved = false
        var news = false
        var timeUp = false
        val state = synchronized(lock) {
            val current = run ?: return null
            current.engine.tick(nowMs)
            val second = nowMs / 1000
            if (second % 10 == 0L) runCatching { current.out.flush() }
            if (second % IDLE_STEP != 0L && viewers == 0 && !Link.watched(nowMs)) return null
            val summary = current.engine.summary()
            current.stillFromMs = maxOf(current.countFromMs, nowMs - summary.stillMs)
            if (current.askedMs > 0 && nowMs - current.stillFromMs < REST_MS) {
                current.askedMs = 0L
                moved = true
            }
            if (Store.settings.value.autoStop) {
                val patience = Store.settings.value.stillMinutes?.let { it * 60_000L } ?: current.engine.profile.stillMs
                // No reception is not standing still; but a measurement forgotten indoors ends too.
                val limit = if (nowMs - current.lastFixMs > NO_FIX_MS) maxOf(patience, INDOORS_MS) else patience
                val otherMoves = mirrorFlow.value?.sessionId == current.id && nowMs - mirrorMovedMs < patience
                when {
                    otherMoves -> Unit
                    current.askedMs == 0L && nowMs - current.stillFromMs > limit -> {
                        current.askedMs = nowMs
                        Notices.askStop(Speedwave.app)
                    }
                    current.askedMs > 0 && nowMs - current.askedMs > ANSWER_MS -> stopNow = true
                }
            }
            if (current.endsMs in 1..nowMs) {
                stopNow = true
                timeUp = true
            } else if (current.endsMs > 0 && !current.endAnnounced && current.endsMs - nowMs <= ANNOUNCE_MS) {
                current.endAnnounced = true
                Notices.endsSoon(Speedwave.app)
            }
            // A new maximum shows on tile and complication too, once a minute at most.
            if (summary.max > current.surfacesMax && nowMs - current.surfacesMs > SURFACES_MS) {
                current.surfacesMax = summary.max
                current.surfacesMs = nowMs
                news = true
            }
            LiveState.of(current.id, Speedwave.device.source, current.engine, nowMs, current.asking, current.endsMs).also { ownFlow.value = it }
        }
        if (moved) Notices.clearAsk(Speedwave.app)
        if (stopNow) {
            stop()
            Notices.stoppedByItself(Speedwave.app, timeUp)
            return null
        }
        if (news) Speedwave.device.surfaces(Speedwave.app)
        Buzz.update(state.sessionId, state.speed, state.max)
        return state
    }

    /** "Keep measuring" as the answer to the question after a long stop. */
    fun goOn() {
        goOnFromOther()
        Link.sendGoOn()
    }

    internal fun goOnFromOther() {
        synchronized(lock) {
            run?.let {
                it.askedMs = 0L
                if (it.endAnnounced) {
                    // "Keep measuring" in the last minute: now with an open end.
                    it.endAnnounced = false
                    it.endsMs = 0L
                    runCatching { it.files.note(it.id, it.startMs, it.engine.profile) }
                }
                it.countFromMs = System.currentTimeMillis()
            }
        }
        Notices.clearAsk(Speedwave.app)
    }

    internal fun onMirror(state: LiveState) {
        val id = state.sessionId
        if (Store.isEnded(id)) {
            // Its "Stop" got lost on the way.
            Link.repeatStop(id)
            return
        }
        adopt(state)
        val now = System.currentTimeMillis()
        val fresh = mirrorFlow.value?.sessionId != id
        mirrorSeenMs = now
        if (fresh) mirrorMovedMs = 0L
        if (state.speed > 0f) mirrorMovedMs = now
        mirrorFlow.value = state
        if (ownFlow.value == null) {
            Notices.showMirror(Speedwave.app, state, fresh)
            if (Speedwave.device.source == Source.Watch) Buzz.update(id, state.speed, state.max)
        }
        if (fresh) {
            Speedwave.device.surfaces(Speedwave.app)
            Speedwave.scope.launch { forget(id) }
        }
    }

    /** Started on both devices before they knew of each other: the earlier one gives the name, so it is one measurement. */
    private fun adopt(theirs: LiveState) = synchronized(lock) {
        val current = run ?: return@synchronized
        if (current.id == theirs.sessionId || demo || theirs.sessionId.startsWith(DemoRide.ID_PREFIX)) return@synchronized
        val theirsFirst = theirs.startMs < current.startMs || theirs.startMs == current.startMs && theirs.sessionId < current.id
        if (!theirsFirst) return@synchronized
        current.id = theirs.sessionId
        runCatching { current.files.note(current.id, current.startMs, current.engine.profile, endsMs = current.endsMs) }
        ownFlow.value = LiveState.of(current.id, Speedwave.device.source, current.engine, System.currentTimeMillis(), current.asking, current.endsMs)
    }

    /** The other device fell silent for long: its measurement is no longer shown here, until it speaks again. */
    private suspend fun forget(id: String) {
        while (mirrorFlow.value?.sessionId == id) {
            val rest = mirrorSeenMs + SILENT_MS - System.currentTimeMillis()
            if (rest <= 0) clearMirror(id) else delay(rest)
        }
    }

    private fun clearMirror(id: String) {
        if (mirrorFlow.value?.sessionId != id) return
        mirrorFlow.value = null
        if (ownFlow.value == null) Notices.clear(Speedwave.app)
        Speedwave.device.surfaces(Speedwave.app)
    }

    /**
     * Measurements cut off (the system ended the app, the battery died): the last one goes on if
     * that was a moment ago, else what was measured is kept. Called when a screen opens.
     */
    fun recover(context: Context) {
        var resumed = false
        synchronized(lock) {
            val open = folder().listFiles().orEmpty().filter { it.extension == "open" && it.name !in keeping && it != run?.files?.meta }
            for (meta in open.sortedByDescending { it.lastModified() }) {
                val files = OpenFiles(meta.nameWithoutExtension)
                val parts = runCatching { meta.readText().split('\t') }.getOrNull()
                val id = parts?.getOrNull(0).orEmpty()
                val startMs = parts?.getOrNull(1)?.toLongOrNull()
                if (parts == null || id.isEmpty() || startMs == null || id.startsWith(DemoRide.ID_PREFIX)) {
                    files.delete()
                    continue
                }
                val fixes = runCatching { SessionCodec.readOpenFixes(files.fixes.readBytes(), startMs) }.getOrDefault(emptyList())
                val profile = Profile.of(parts.getOrNull(2))
                val stopped = parts.getOrNull(3)?.toLongOrNull()
                val lastMs = fixes.lastOrNull()?.timeMs ?: startMs
                Log.i(TAG, "recovering ${fixes.size} fixes")
                if (run == null && stopped == null && !Store.isEnded(id) && System.currentTimeMillis() - lastMs < RESUME_MS && hasPermission(context)) {
                    begin(id, startMs, profile, fixes, files, parts.getOrNull(4)?.toLongOrNull() ?: 0)
                    resumed = true
                } else {
                    val end = stopped ?: lastMs
                    keeping += meta.name
                    Store.markEnded(id)
                    val session = Session(id, startMs, end, profile, Speedwave.device.source, fixes.filter { it.timeMs <= end })
                    Speedwave.scope.launch { keep(session, files) }
                }
            }
        }
        if (resumed) launchService(context)
    }

    private fun folder() = File(Speedwave.app.noBackupFilesDir, "open").apply { mkdirs() }

    private const val MIN_FIXES = 10
    private const val IDLE_STEP = 5L
    private const val ANSWER_MS = 5 * 60_000L
    private const val ANNOUNCE_MS = 60_000L
    private const val RESUME_MS = 15 * 60_000L
    private const val REST_MS = 5_000L
    private const val NO_FIX_MS = 30_000L
    private const val INDOORS_MS = 30 * 60_000L
    private const val FRESH_MS = 15_000L
    private const val SILENT_MS = 10 * 60_000L
    private const val SURFACES_MS = 60_000L
}
