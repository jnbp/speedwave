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
    val limitMinutes: Int get() = values[LIMIT]?.value?.toIntOrNull()?.coerceAtLeast(0) ?: 0

    /** What was chosen for tile, widget and quick settings, which cannot ask; -1: the same as in the app. */
    val quickChoice: Int get() = values[QUICK]?.value?.toIntOrNull()?.takeIf { it >= 0 } ?: -1

    /** Minutes a start from there runs; 0: open end. */
    val quickMinutes: Int get() = if (quickChoice >= 0) quickChoice else limitMinutes

    /** "Start" asks for how long. */
    val askDuration: Boolean get() = flag(ASK_DURATION, false)

    /** Buzz above this speed, in km/h; 0: never. */
    val warnKmh: Int get() = values[WARN]?.value?.toIntOrNull()?.coerceAtLeast(0) ?: 0

    /** Buzz after a new maximum. */
    val buzzMax: Boolean get() = flag(BUZZ_MAX, true)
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
        fun viewKey(on: Source) = "view" + on.name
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
        val LIMIT_CHOICES = listOf(0, 5, 10, 15, 20, 30, 45, 60, 90, 120, 180, 240, 360, 480)

        /** The few that "Start" offers when it asks. */
        val LIMIT_SHORT = listOf(0, 15, 30, 60, 120, 240)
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
