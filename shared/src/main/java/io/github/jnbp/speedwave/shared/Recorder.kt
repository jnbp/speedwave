package io.github.jnbp.speedwave.shared

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.util.Log
import androidx.core.content.ContextCompat
import io.github.jnbp.speedwave.core.Counting
import io.github.jnbp.speedwave.core.DemoRide
import io.github.jnbp.speedwave.core.Fix
import io.github.jnbp.speedwave.core.FixWriter
import io.github.jnbp.speedwave.core.GpsPace
import io.github.jnbp.speedwave.core.LiveState
import io.github.jnbp.speedwave.core.Mode
import io.github.jnbp.speedwave.core.Profile
import io.github.jnbp.speedwave.core.Session
import io.github.jnbp.speedwave.core.SessionCodec
import io.github.jnbp.speedwave.core.Source
import io.github.jnbp.speedwave.core.Settings
import io.github.jnbp.speedwave.core.SpeedEngine
import io.github.jnbp.speedwave.core.dayEndMs
import io.github.jnbp.speedwave.core.mergeFixes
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
        var endAnnouncedMs = 0L

        /** How often the receiver is asked; it rests on a whole day where nothing happens. */
        var paceMs = GpsPace.FULL_MS

        /** Moved a moment ago: no rest before this. */
        var awakeUntilMs = 0L
        val day get() = engine.counting.day
        val asking get() = askedMs > 0 || endAnnounced
        var surfacesMax = 0f
    }

    /** A measurement as it is written while it runs, one pair of files each. */
    private class OpenFiles(name: String) {
        val meta = File(folder(), "$name.open")
        val fixes = File(folder(), "$name.fixes")

        /** [endMs]: stopped, and only not yet in the history. */
        fun note(id: String, startMs: Long, engine: SpeedEngine, endMs: Long? = null, endsMs: Long = 0) =
            meta.writeText("$id\t$startMs\t${engine.profile.id}\t${endMs ?: ""}\t$endsMs\t${engine.counting.encode()}")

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
    private var guardedMs = 0L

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

    /** How often the receiver should report right now, in ms. */
    internal val paceMs: Long get() = run?.paceMs ?: GpsPace.FULL_MS

    /** The self-test: the fixes come from [DemoRide], the receiver stays off. */
    internal val demo: Boolean get() = run?.id?.startsWith(DemoRide.ID_PREFIX) == true

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** The receiver is switched off in the settings of this device: then there is nothing to wait for. */
    fun gpsOff(context: Context): Boolean = !demo &&
        !context.getSystemService(LocationManager::class.java).let { it.isLocationEnabled && it.isProviderEnabled(LocationManager.GPS_PROVIDER) }

    /** Starts measuring here, for [minutes] (0: open end, [Settings.DAY]: a whole day; the self-test always runs through). Only from a visible screen: Android gives a service no location otherwise. */
    fun start(context: Context, joinId: String? = null, demo: Boolean = false, minutes: Int = Store.settings.value.limitMinutes) {
        // The other device rides only a made-up ride: nothing to measure here.
        if (!hasPermission(context) || joinId != null && (Store.isEnded(joinId) || joinId.startsWith(DemoRide.ID_PREFIX))) return
        synchronized(lock) {
            if (run != null) return
            val now = System.currentTimeMillis()
            val settings = Store.settings.value
            val day = !demo && minutes == Settings.DAY
            // Joining counts as the other device does.
            val other = mirrorFlow.value?.takeIf { it.sessionId == joinId }
            // Measured here before the other device took over: goes on from there.
            val before = joinId?.let(Store::takeAside)
            val own = now.toString(36) + "-" + Random.nextInt(36 * 36 * 36).toString(36)
            begin(
                joinId ?: if (demo) DemoRide.ID_PREFIX + own else own, before?.startMs ?: now,
                other?.profile ?: before?.profile ?: if (demo) Profile.Skateboard else settings.profile, before?.fixes.orEmpty(),
                other?.counting ?: before?.counting ?: if (demo) Counting() else settings.counting(day),
                endsMs = when {
                    other != null -> other.endsMs
                    demo || minutes <= 0 -> 0
                    day -> dayEndMs(now, settings.dayEnd)
                    else -> now + minutes * 60_000L
                },
            )
        }
        finished.value = null
        SilenceGuard.cancel(context)
        Notices.clearLost(context)
        launchService(context)
        TouchLock.onStart()
    }

    private fun launchService(context: Context) {
        if (!RecordingService.launch(context)) stop()
        Link.pokeLive()
        Speedwave.device.surfaces(Speedwave.app)
    }

    private fun begin(id: String, startMs: Long, profile: Profile, before: List<Fix>, counting: Counting, files: OpenFiles = OpenFiles(System.currentTimeMillis().toString(36)), endsMs: Long = 0) {
        // What was there is written anew beside the old file, so nothing is lost if this is cut off.
        val fresh = File(files.fixes.path + ".new")
        FileOutputStream(fresh).buffered().let(::DataOutputStream).use { out ->
            val writer = FixWriter(out, startMs)
            before.forEach(writer::write)
        }
        fresh.renameTo(files.fixes)
        val engine = SpeedEngine(profile, startMs, counting)
        files.note(id, startMs, engine, endsMs = endsMs)
        val out = DataOutputStream(FileOutputStream(files.fixes, true).buffered())
        val writer = FixWriter(out, startMs, before.lastOrNull())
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
            runCatching { current.files.note(current.id, current.startMs, current.engine, end) }
            keeping += current.files.meta.name
            // Standing about after the last ride is no part of it.
            val fixes = current.fixes.filter { it.timeMs <= end }
            Session(current.id, current.startMs, end, current.engine.profile, Speedwave.device.source, fixes, current.engine.counting) to current.files
        }
        Store.markEnded(session.id)
        TouchLock.unlock()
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
            if (current.day && fix.speed >= SpeedEngine.REAL_SPEED) {
                current.awakeUntilMs = fix.timeMs + AWAKE_MS
                if (current.paceMs == GpsPace.REST_MS) current.paceMs = GpsPace.FULL_MS
            }
            runCatching { current.writer.write(fix) }
        }
    }

    internal fun demoFix(nowMs: Long) {
        val startMs = run?.startMs ?: return
        onFix(DemoRide.fix(startMs, nowMs - startMs))
    }

    /** Whether the values are needed every second even if nobody looks: to be said or felt in time. */
    private fun urgent(run: Run) = Store.settings.value.warnKmh > 0 || Voice.speaksHere() || run.engine.counting.mode == Mode.Laps || run.engine.counting.mode == Mode.Sprint

    /** Once a second while measuring. [awake]: the display is on, so the notification may be seen. Returns the state when it was worked out. */
    internal fun onTick(nowMs: Long, awake: Boolean): LiveState? {
        var stopNow = false
        var empty = false
        var moved = false
        var news = false
        var timeUp = false
        val state = synchronized(lock) {
            val current = run ?: return null
            current.engine.tick(nowMs)
            val second = nowMs / 1000
            if (second % 10 == 0L) runCatching { current.out.flush() }
            if (second % IDLE_STEP != 0L && viewers == 0 && !awake && !Link.watched(nowMs) && !urgent(current)) return null
            val summary = current.engine.summary()
            current.stillFromMs = maxOf(current.countFromMs, nowMs - summary.stillMs)
            if (current.askedMs > 0 && nowMs - current.stillFromMs < REST_MS) {
                current.askedMs = 0L
                moved = true
            }
            // On a whole day a break ends nothing.
            if (Store.settings.value.autoStop && !current.day) {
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
            if (current.day) {
                current.paceMs = if (nowMs < current.awakeUntilMs) GpsPace.of(current.engine.counting, summary.onLift, 0) else GpsPace.of(current.engine.counting, summary.onLift, summary.stillMs)
                if (second % 30 == 0L && Battery.below(Speedwave.app, Store.settings.value.dayBattery)) {
                    stopNow = true
                    empty = true
                } else if (current.endsMs in 1..nowMs) {
                    // Still on the way: asked first, and ended only once standing.
                    if (!current.endAnnounced) {
                        current.endAnnounced = true
                        current.endAnnouncedMs = nowMs
                        Notices.dayOver(Speedwave.app)
                    } else if (nowMs - current.endAnnouncedMs > ANSWER_MS && summary.stillMs > ANSWER_MS) {
                        stopNow = true
                        timeUp = true
                    }
                }
            } else if (current.endsMs in 1..nowMs) {
                stopNow = true
                timeUp = true
            } else if (current.endsMs > 0 && !current.endAnnounced && current.endsMs - nowMs <= ANNOUNCE_MS) {
                current.endAnnounced = true
                Notices.endsSoon(Speedwave.app)
                Voice.say { it.endsSoon }
            }
            // A new maximum shows on tile and complication too, once a minute at most.
            if (summary.max > current.surfacesMax && nowMs - current.surfacesMs > SURFACES_MS) {
                current.surfacesMax = summary.max
                current.surfacesMs = nowMs
                news = true
            }
            LiveState.of(
                current.id, Speedwave.device.source, current.engine, nowMs, current.asking, current.endsMs, maxOf(SpeedEngine.STALE_MS, current.paceMs * 2),
            ).also { ownFlow.value = it }
        }
        if (moved) Notices.clearAsk(Speedwave.app)
        if (stopNow) {
            if (empty) Voice.say { it.batteryStop }
            stop()
            Notices.stoppedByItself(Speedwave.app, if (empty) R.string.battery_low_text else if (timeUp) R.string.time_up_text else R.string.stopped_text)
            return null
        }
        if (news) Speedwave.device.surfaces(Speedwave.app)
        Buzz.update(state)
        Voice.update(state)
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
                    runCatching { it.files.note(it.id, it.startMs, it.engine) }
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
        if (leansOnPhone(state)) {
            // Put off with every message; it wakes the watch even when the app is asleep.
            if (now - guardedMs > GUARD_STEP_MS || fresh) {
                guardedMs = now
                SilenceGuard.set(Speedwave.app, id, now + LOST_MS)
                Notices.clearLost(Speedwave.app)
            }
        }
        if (ownFlow.value == null) {
            Notices.showMirror(Speedwave.app, state, fresh)
            Buzz.update(state)
            Voice.update(state)
            // To be said or felt in time, the values are needed every second.
            if (Voice.speaksHere() || Speedwave.device.source == Source.Watch && Store.settings.value.warnKmh > 0) Link.askForLive()
        } else if (state.counting.day && state.source == Source.Phone && Speedwave.device.source == Source.Watch) {
            handOver(state)
        }
        if (fresh) {
            if (ownFlow.value == null) TouchLock.onStart()
            Speedwave.device.surfaces(Speedwave.app)
            Speedwave.scope.launch { forget(id) }
        }
    }

    /**
     * A whole day started on the watch goes on on the phone, which has the bigger battery. What the
     * watch measured until then is laid aside and joined to the rest at the end.
     */
    private fun handOver(state: LiveState) {
        val (session, files) = synchronized(lock) {
            val current = run ?: return
            // Only once the phone has reception, and not when both were asked to measure.
            if (current.id != state.sessionId || !state.hasFix || demo || Store.settings.value.measureBoth) return
            run = null
            runCatching { current.out.close() }
            ownFlow.value = null
            Session(
                current.id, current.startMs, maxOf(current.lastFixMs, current.startMs), current.engine.profile, Speedwave.device.source, current.fixes.toList(), current.engine.counting,
            ) to current.files
        }
        if (runCatching { Store.setAside(session) }.isSuccess) files.delete()
        Link.sendPart(session)
        RecordingService.halt(Speedwave.app)
        Notices.clearAsk(Speedwave.app)
    }

    /** The first part of a whole day, from the device that measured until now: the own measurement begins with it. */
    internal fun takePart(part: Session) {
        val old = synchronized(lock) {
            val current = run?.takeIf { it.id == part.id } ?: return@synchronized null
            val fixes = mergeFixes(part.fixes, current.fixes)
            runCatching { current.out.close() }
            begin(current.id, minOf(part.startMs, current.startMs), current.engine.profile, fixes, current.engine.counting, endsMs = current.endsMs)
            run?.let {
                it.countFromMs = current.countFromMs
                it.lastFixMs = current.lastFixMs
                it.endAnnounced = current.endAnnounced
                it.endAnnouncedMs = current.endAnnouncedMs
                it.paceMs = current.paceMs
                it.awakeUntilMs = current.awakeUntilMs
            }
            current.files
        }
        if (old != null) old.delete()
        // Stopped already: joined to what is in the history.
        else if (Store.has(part.id)) Store.save(part)?.let(Link::sendSession)
    }

    /** Started on both devices before they knew of each other: the earlier one gives the name, so it is one measurement. */
    private fun adopt(theirs: LiveState) = synchronized(lock) {
        val current = run ?: return@synchronized
        if (current.id == theirs.sessionId || demo || theirs.sessionId.startsWith(DemoRide.ID_PREFIX)) return@synchronized
        val theirsFirst = theirs.startMs < current.startMs || theirs.startMs == current.startMs && theirs.sessionId < current.id
        if (!theirsFirst) return@synchronized
        current.id = theirs.sessionId
        runCatching { current.files.note(current.id, current.startMs, current.engine, endsMs = current.endsMs) }
        ownFlow.value = LiveState.of(current.id, Speedwave.device.source, current.engine, System.currentTimeMillis(), current.asking, current.endsMs)
    }

    /** The other device fell silent for long: its measurement is no longer shown here, until it speaks again. */
    private suspend fun forget(id: String) {
        while (mirrorFlow.value?.sessionId == id) {
            val rest = mirrorSeenMs + (if (mirrorFlow.value?.counting?.day == true) SILENT_DAY_MS else SILENT_MS) - System.currentTimeMillis()
            if (rest <= 0) clearMirror(id) else delay(rest)
        }
    }

    /** Whether the watch only shows a whole day that the phone measures: then somebody has to notice when that falls silent. */
    private fun leansOnPhone(state: LiveState) = state.counting.day && state.source == Source.Phone && Speedwave.device.source == Source.Watch

    /** The alarm set with the last word of the phone went off: nothing since. Better the watch goes on than nobody. */
    internal fun onSilence(id: String) {
        if (run == null && !Store.isEnded(id)) Notices.dayLost(Speedwave.app, id)
    }

    private fun clearMirror(id: String) {
        if (mirrorFlow.value?.sessionId != id) return
        mirrorFlow.value = null
        SilenceGuard.cancel(Speedwave.app)
        Notices.clearLost(Speedwave.app)
        if (ownFlow.value == null) {
            TouchLock.unlock()
            Notices.clearAsk(Speedwave.app)
        }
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
                val counting = Counting.decode(parts.getOrNull(5))
                val stopped = parts.getOrNull(3)?.toLongOrNull()
                val lastMs = fixes.lastOrNull()?.timeMs ?: startMs
                Log.i(TAG, "recovering ${fixes.size} fixes")
                if (run == null && stopped == null && !Store.isEnded(id) && System.currentTimeMillis() - lastMs < (if (counting.day) RESUME_DAY_MS else RESUME_MS) && hasPermission(context)) {
                    begin(id, startMs, profile, fixes, counting, files, parts.getOrNull(4)?.toLongOrNull() ?: 0)
                    resumed = true
                } else {
                    val end = stopped ?: lastMs
                    keeping += meta.name
                    Store.markEnded(id)
                    val session = Session(id, startMs, end, profile, Speedwave.device.source, fixes.filter { it.timeMs <= end }, counting)
                    Speedwave.scope.launch { keep(session, files) }
                }
            }
        }
        if (resumed) launchService(context)
    }

    private fun folder() = File(Speedwave.app.noBackupFilesDir, "open").apply { mkdirs() }

    private const val MIN_FIXES = 10
    private const val IDLE_STEP = 5L
    private const val AWAKE_MS = 60_000L
    private const val ANSWER_MS = 5 * 60_000L
    private const val ANNOUNCE_MS = 60_000L
    private const val RESUME_MS = 15 * 60_000L
    // Lunch indoors, without a single fix.
    private const val RESUME_DAY_MS = 3 * 60 * 60_000L
    private const val LOST_MS = 3 * 60_000L
    private const val GUARD_STEP_MS = 20_000L
    private const val REST_MS = 5_000L
    private const val NO_FIX_MS = 30_000L
    private const val INDOORS_MS = 30 * 60_000L
    private const val FRESH_MS = 15_000L
    private const val SILENT_MS = 10 * 60_000L
    private const val SILENT_DAY_MS = 60 * 60_000L
    private const val SURFACES_MS = 60_000L
}
