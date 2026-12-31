package io.github.jnbp.speedwave.core

enum class SpeedUnit(val id: String, val factor: Float, val label: String) {
    Kmh("kmh", 3.6f, "km/h"),
    Mph("mph", 2.2369363f, "mph"),
    Ms("ms", 1f, "m/s");

    val metric: Boolean get() = this != Mph
}

enum class MainView(val id: String) { Dial("dial"), Number("number"), Curve("curve"), Map("map") }

enum class DialStyle(val id: String) { Rotating("rotating"), Arc("arc"), Needle("needle") }

/** What the always-on screen and the small lines show. */
enum class Metric(val id: String) {
    Max("max"), AverageMoving("avg"), AverageTotal("avgTotal"), Distance("distance"),
    Duration("duration"), Descent("descent"), Speed("speed"), Battery("battery"),
}

/**
 * The settings phone and watch share. Every value carries the time it was changed, and a merge
 * keeps the later one of each: a change made on either device while apart survives.
 */
class Settings private constructor(private val values: Map<String, Stamped>) {
    data class Stamped(val value: String, val changedMs: Long)

    constructor() : this(emptyMap())

    val unit: SpeedUnit get() = pick(UNIT, SpeedUnit.entries, SpeedUnit::id, SpeedUnit.Kmh)
    val profile: Profile get() = Profile.of(values[PROFILE]?.value)

    /** The page shown last, kept per device: turning the crown does not turn the page on the phone. */
    fun view(on: Source): MainView = pick(viewKey(on), MainView.entries, MainView::id, MainView.Dial)

    /** With a mode, the picture of the mode takes the place of the curve and comes first. */
    fun view(on: Source, mode: Mode): MainView = if (mode == Mode.All) view(on) else pick(viewKey(on, mode), MainView.entries, MainView::id, MainView.Curve)

    /** What is counted; as long as nothing was chosen, what suits the sport. */
    val mode: Mode get() = values[MODE]?.value?.let(Mode::of) ?: profile.mode

    /** The speed to sprint to, in the unit shown. */
    val sprintTarget: Int get() = values[SPRINT]?.value?.toIntOrNull()?.takeIf { it > 0 } ?: if (unit == SpeedUnit.Ms) 10 else if (unit == SpeedUnit.Mph) 20 else 30

    fun counting(day: Boolean): Counting = Counting(mode, sprintTarget / unit.factor, day)

    /** When a whole day ends, in minutes after midnight; -1: only by hand. */
    val dayEnd: Int get() = values[DAY_END]?.value?.toIntOrNull()?.takeIf { it in -1 until 24 * 60 } ?: (17 * 60)

    /** A whole day stops and saves below this charge, in percent. */
    val dayBattery: Int get() = values[DAY_BATTERY]?.value?.toIntOrNull()?.takeIf { it in 5..40 } ?: 15
    val dial: DialStyle get() = pick(DIAL, DialStyle.entries, DialStyle::id, DialStyle.Rotating)

    /** The dial leaves a rim for the curved clock; off, it fills the watch and the clock moves inside. */
    val dialRim: Boolean get() = flag(DIAL_RIM, false)

    /** Colour fills the dial up to the speed. */
    val dialFill: Boolean get() = flag(DIAL_FILL, true)
    val measureBoth: Boolean get() = flag(BOTH, false)
    val autoStop: Boolean get() = flag(AUTO_STOP, true)

    /** Minutes of standing still before the question comes; null: as it suits the activity. */
    val stillMinutes: Int? get() = values[STILL]?.value?.toIntOrNull()?.takeIf { it > 0 }

    /** Minutes after which every measurement ends, moving or not; 0: never. */
    val limitMinutes: Int get() = values[LIMIT]?.value?.toIntOrNull()?.let(::offered) ?: 0

    /** What was chosen for tile, widget and quick settings, which cannot ask; -1: the same as in the app. */
    val quickChoice: Int get() = values[QUICK]?.value?.toIntOrNull()?.takeIf { it >= 0 }?.let(::offered) ?: -1

    /** Minutes a start from there runs; 0: open end. */
    val quickMinutes: Int get() = if (quickChoice >= 0) quickChoice else limitMinutes

    /** "Start" asks for how long. */
    val askDuration: Boolean get() = flag(ASK_DURATION, false)

    /** Buzz above this speed, in km/h; 0: never. */
    val warnKmh: Int get() = values[WARN]?.value?.toIntOrNull()?.coerceAtLeast(0) ?: 0

    /** Buzz after a new maximum. */
    val buzzMax: Boolean get() = flag(BUZZ_MAX, true)

    /** Buzz after the best of all rides. */
    val buzzRecord: Boolean get() = flag(BUZZ_RECORD, true)
    val buzzLevel: BuzzLevel get() = pick(BUZZ_LEVEL, BuzzLevel.entries, BuzzLevel::id, BuzzLevel.Strong)
    val buzzWhere: BuzzWhere get() = pick(BUZZ_WHERE, BuzzWhere.entries, BuzzWhere::id, BuzzWhere.Watch)

    /** The live speed with one decimal. */
    val decimal: Boolean get() = flag(DECIMAL, false)

    /** Locked against touches from the start of a measurement on, set for each device. */
    fun lockAtStart(on: Source): Boolean = flag(lockKey(on), false)

    val voice: VoiceLevel get() = pick(VOICE, VoiceLevel.entries, VoiceLevel::id, VoiceLevel.Off)
    val voiceMuted: Set<Said>
        get() = values[VOICE_MUTED]?.value.orEmpty().split(',').mapNotNull { id -> Said.entries.firstOrNull { it.id == id } }.toSet()
    val voiceWhere: VoiceWhere get() = pick(VOICE_WHERE, VoiceWhere.entries, VoiceWhere::id, VoiceWhere.Auto)

    /** Speak out loud when no headphones are connected. */
    val voiceAloud: Boolean get() = flag(VOICE_ALOUD, false)
    val keepScreenOn: Boolean get() = flag(SCREEN_ON, true)
    val ambient: Metric get() = pick(AMBIENT, Metric.entries, Metric::id, Metric.Max)
    val ambientSmall: Set<Metric>
        get() = (values[AMBIENT_SMALL]?.value ?: Metric.Duration.id).split(',')
            .mapNotNull { id -> Metric.entries.firstOrNull { it.id == id } }.toSet()

    fun with(key: String, value: String, nowMs: Long): Settings {
        // Never older than what it replaces, even when a clock was set back.
        val stamp = maxOf(nowMs, (values[key]?.changedMs ?: 0) + 1)
        return Settings(values + (key to Stamped(value, stamp)))
    }

    fun merge(other: Settings): Settings {
        val merged = values.toMutableMap()
        for ((key, theirs) in other.values) {
            val ours = merged[key]
            // The same instant on both: decided by the value, so both devices decide alike.
            if (ours == null || theirs.changedMs > ours.changedMs ||
                (theirs.changedMs == ours.changedMs && theirs.value > ours.value)
            ) merged[key] = theirs
        }
        return Settings(merged)
    }

    fun encode(): String = values.entries.sortedBy { it.key }.joinToString("\n") { (key, it) -> "$key\t${it.changedMs}\t${it.value}" }

    private fun flag(key: String, default: Boolean) = values[key]?.value?.let { it == "1" } ?: default

    private fun <T> pick(key: String, from: List<T>, id: (T) -> String, default: T): T =
        values[key]?.value?.let { wanted -> from.firstOrNull { id(it) == wanted } } ?: default

    override fun equals(other: Any?) = other is Settings && other.values == values
    override fun hashCode() = values.hashCode()

    companion object {
        const val UNIT = "unit"
        const val PROFILE = "profile"
        fun viewKey(on: Source, mode: Mode = Mode.All) = if (mode == Mode.All) "view" + on.name else "viewMode" + on.name
        const val DIAL = "dial"
        const val DIAL_RIM = "dialRim"
        const val DIAL_FILL = "dialFill"
        const val BOTH = "both"
        const val AUTO_STOP = "autoStop"
        const val STILL = "stillMin"
        const val LIMIT = "limitMin"
        const val QUICK = "quickMin"
        const val ASK_DURATION = "askDuration"
        const val WARN = "warnKmh"
        const val BUZZ_MAX = "buzzMax"
        val STILL_CHOICES = listOf(0, 1, 2, 3, 5, 10, 15, 20, 30, 45, 60)
        const val BUZZ_RECORD = "buzzRecord"
        const val BUZZ_LEVEL = "buzzLevel"
        const val BUZZ_WHERE = "buzzWhere"
        const val DECIMAL = "decimal"
        fun lockKey(on: Source) = "lock" + on.name
        const val VOICE = "voice"
        const val VOICE_MUTED = "voiceMuted"
        const val VOICE_WHERE = "voiceWhere"
        const val VOICE_ALOUD = "voiceAloud"
        const val MODE = "mode"
        const val SPRINT = "sprint"
        const val DAY_END = "dayEnd"
        const val DAY_BATTERY = "dayBattery"

        /** In place of minutes: a whole day. */
        const val DAY = 1440
        val LIMIT_CHOICES = listOf(0, 5, 10, 15, 30, 45, 60, 120, 240, DAY)

        /** A time an earlier version offered becomes the next longer one, so no ride ends early; beyond four hours: no end. */
        private fun offered(minutes: Int): Int = if (minutes == DAY) DAY else (LIMIT_CHOICES - DAY).firstOrNull { it >= minutes } ?: 0

        /** The few that "Start" offers when it asks. */
        val LIMIT_SHORT = listOf(0, 15, 30, 60, 120, DAY)
        val SPRINT_CHOICES = listOf(5, 10, 15, 20, 25, 30, 40, 50, 60, 80, 100)
        val QUICK_CHOICES = listOf(-1) + LIMIT_CHOICES
        val WARN_CHOICES = listOf(0, 10, 15, 20, 25, 30, 35, 40, 45, 50, 60, 70, 80, 90, 100, 120, 130, 160, 200)
        const val SCREEN_ON = "screenOn"
        const val AMBIENT = "ambient"
        const val AMBIENT_SMALL = "ambientSmall"

        fun decode(text: String): Settings = Settings(
            text.lineSequence().mapNotNull { line ->
                val parts = line.split('\t', limit = 3)
                val stamp = parts.getOrNull(1)?.toLongOrNull()
                if (parts.size == 3 && stamp != null) parts[0] to Stamped(parts[2], stamp) else null
            }.toMap(),
        )
    }
}
