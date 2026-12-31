package io.github.jnbp.speedwave.core

import java.util.Locale
import kotlin.math.roundToInt

/** How much is said. */
enum class VoiceLevel(val id: String) { Off("off"), Low("low"), Middle("middle"), High("high") }

/** Which device speaks; [Auto]: the one with headphones. */
enum class VoiceWhere(val id: String) { Auto("auto"), Phone("phone"), Watch("watch") }

/** Everything that can be said on a ride, each to be switched off on its own. */
enum class Said(val id: String, val from: VoiceLevel) {
    Max("max", VoiceLevel.Low),
    Record("record", VoiceLevel.Low),
    Distance("distance", VoiceLevel.Middle),
    Limit("limit", VoiceLevel.Middle),
    Run("run", VoiceLevel.Middle),
    Lap("lap", VoiceLevel.Middle),
    Sprint("sprint", VoiceLevel.Middle),
    Speed("speed", VoiceLevel.High),
    Battery("battery", VoiceLevel.High),
}

/** A sentence: the recordings it is put together from, and the same as text. */
data class Sentence(val said: Said?, val pieces: List<String>, val text: String)

/** Puts sentences together from the recorded pieces, in German or English. */
class Speech(private val unit: SpeedUnit, private val german: Boolean) {
    private val locale = if (german) Locale.GERMAN else Locale.ENGLISH

    /** Numbers up to 250 are recorded; what is above falls back to the voice of the system. */
    private fun number(value: Int) = "n$value"

    /** One decimal, unless it is a zero or the number is large. */
    private fun fine(value: Double): Pair<List<String>, String> {
        val tenths = (value * 10).roundToInt()
        return if (tenths % 10 == 0 || tenths >= 1000) listOf(number((tenths / 10.0).roundToInt())) to (tenths / 10.0).roundToInt().toString()
        else listOf(number(tenths / 10), "p${tenths % 10}") to String.format(locale, "%.1f", tenths / 10.0)
    }

    private fun whole(speed: Float) = (speed * unit.factor).roundToInt()

    private fun speed(said: Said, lead: String, words: String, speed: Float) =
        Sentence(said, listOf(lead, number(whole(speed))), "$words ${whole(speed)}")

    fun max(speed: Float) = speed(Said.Max, "max", if (german) "Neues Maximum:" else "New top speed:", speed)
    fun record(speed: Float) = speed(Said.Record, "record", if (german) "Neuer Rekord:" else "New record:", speed)
    fun speed(speed: Float) = speed(Said.Speed, "speed", if (german) "Tempo:" else "Speed:", speed)
    fun limit(speed: Float) = speed(Said.Limit, "limit", if (german) "Dein Limit:" else "Your limit:", speed)

    private fun way(metres: Double): Pair<List<String>, String> {
        val value = metres / if (unit.metric) 1000.0 else 1609.344
        val (pieces, text) = fine(value)
        val one = text == "1"
        val name = if (unit.metric) { if (one) "one_km" else "km" } else if (one) "one_mile" else "miles"
        val word = when (name) {
            "one_km" -> if (german) "Ein Kilometer" else "One kilometre"
            "km" -> if (german) "$text Kilometer" else "$text kilometres"
            "one_mile" -> if (german) "Eine Meile" else "One mile"
            else -> if (german) "$text Meilen" else "$text miles"
        }
        return (if (one) listOf(name) else pieces + name) to word
    }

    fun distance(metres: Double): Sentence {
        val (pieces, text) = way(metres)
        return Sentence(Said.Distance, listOf("distance") + pieces, (if (german) "Strecke: " else "Distance: ") + text)
    }

    /** After a run: its number, how long it was and its top speed. */
    fun run(number: Int, metres: Double, max: Float): Sentence {
        val (pieces, text) = way(metres)
        return Sentence(
            Said.Run, listOf("run", number(number)) + pieces + listOf("top", number(whole(max))),
            if (german) "Abfahrt $number: $text. Maximum ${whole(max)}" else "Run $number: $text. Top speed ${whole(max)}",
        )
    }

    private fun time(ms: Long): Pair<List<String>, String> {
        val tenths = (ms + 50) / 100
        val minutes = (tenths / 600).toInt()
        val rest = tenths % 600 / 10.0
        val pieces = ArrayList<String>()
        if (minutes == 1) pieces += "one_minute" else if (minutes > 1) pieces += listOf(number(minutes), "minutes")
        pieces += fine(rest).first + "seconds"
        val seconds = fine(rest).second + if (german) " Sekunden" else " seconds"
        val lead = when {
            minutes == 0 -> ""
            minutes == 1 -> if (german) "Eine Minute, " else "One minute, "
            else -> if (german) "$minutes Minuten, " else "$minutes minutes, "
        }
        return pieces to lead + seconds
    }

    fun lap(ms: Long, best: Boolean): Sentence {
        val (pieces, text) = time(ms)
        val words = if (german) { if (best) "Beste Runde: " else "Runde: " } else if (best) "Best lap: " else "Lap: "
        return Sentence(Said.Lap, listOf(if (best) "best_lap" else "lap") + pieces, words + text)
    }

    fun sprint(ms: Long, best: Boolean): Sentence {
        val (pieces, text) = time(ms)
        val words = if (german) { if (best) "Bester Sprint: " else "Sprint: " } else if (best) "Best sprint: " else "Sprint: "
        return Sentence(Said.Sprint, listOf(if (best) "best_sprint" else "sprint") + pieces, words + text)
    }

    fun battery(percent: Int) =
        Sentence(Said.Battery, listOf("battery", number(percent), "percent"), if (german) "Akku: $percent Prozent" else "Battery: $percent percent")

    val ready: Sentence get() = Sentence(null, listOf("ready"), if (german) "Ich bin bereit." else "I am ready.")
    val batteryStop: Sentence
        get() = Sentence(null, listOf("battery_stop"), if (german) "Wenig Akku. Die Messung wird gespeichert." else "Battery low. Saving your recording.")
    val endsSoon: Sentence get() = Sentence(null, listOf("ends_soon"), if (german) "Die Zeit ist gleich um." else "Your time is almost up.")
}

/**
 * Decides once a second what is worth saying: one sentence at a time, the most important first,
 * and with quiet in between.
 */
class Announcer(private val sessionId: String) {
    private val limit = LimitAlert()
    private var state: LiveState? = null
    private var quietUntilMs = 0L
    private var spokenMax = 0f
    private var maxSaidMs = 0L
    private var recordSaid = false
    private var wayStep = 0.0
    private var nextWay = 0.0
    private var speedSaidMs = 0L
    private var batterySaid = -1
    private val waiting = ArrayDeque<Sentence>()

    /** The sentence to say now, or null. [record]: the best of all rides before, in m/s. */
    fun update(now: LiveState, settings: Settings, speech: Speech, record: Float, battery: Int): Sentence? {
        if (now.sessionId != sessionId) return null
        val before = state
        state = now
        val time = now.sentMs
        if (before == null) {
            // Joined on the way: what was before is no news.
            spokenMax = now.max
            speedSaidMs = time
            batterySaid = battery / 10
            wayStep = stepOf(now, settings.unit)
            nextWay = (kotlin.math.floor(now.distance / wayStep) + 1) * wayStep
            return null
        }
        val muted = settings.voiceMuted
        fun wants(said: Said) = settings.voice >= said.from && said !in muted

        // Over the limit: at once, it is useless later.
        if (limit.update(now.speed, settings.warnKmh / 3.6f) && wants(Said.Limit)) {
            quietUntilMs = time + PAUSE_MS
            return speech.limit(settings.warnKmh / 3.6f)
        }
        val unit = 1 / settings.unit.factor
        val peakOver = now.speed < now.max - 0.5f
        val firstMax = spokenMax == 0f
        if (now.max >= 3f && now.max > spokenMax + unit * 0.95f && peakOver) {
            val isRecord = record > 0f && now.max > record + 0.02f
            if (isRecord && !recordSaid && wants(Said.Record)) {
                waiting.addFirst(speech.record(now.max))
                recordSaid = true
                maxSaidMs = time
                spokenMax = now.max
            } else if (time - maxSaidMs > MAX_STEP_MS || firstMax) {
                // The first peak of a ride is no news, but the next ones are measured by it.
                if (!firstMax && wants(Said.Max)) waiting.addFirst(speech.max(now.max))
                maxSaidMs = time
                spokenMax = now.max
            }
        }
        // By more than one: a part measured by the other device came in, and is no news.
        if (now.tally.laps == before.tally.laps + 1 && wants(Said.Lap)) {
            waiting.addFirst(speech.lap(now.tally.lastLapMs, now.tally.laps > 1 && now.tally.lastLapMs <= now.tally.bestLapMs))
        }
        if (now.tally.sprints == before.tally.sprints + 1 && wants(Said.Sprint)) {
            waiting.addFirst(speech.sprint(now.tally.lastSprintMs, now.tally.sprints > 1 && now.tally.lastSprintMs <= now.tally.bestSprintMs))
        }
        val run = before.current
        if (now.counting.mode == Mode.Descents && run != null && now.current == null && wants(Said.Run)) {
            val metres = before.distance - runStartWay
            // Its metres down are gone again when it did not count as a run.
            if (metres > 100 && now.tally.drop > 0f && now.tally.drop >= before.tally.drop - 1f) waiting.addLast(speech.run(before.runNumber, metres, run.max))
        }
        if (now.current != null && (run == null || run.number != now.current.number)) runStartWay = before.distance
        if (now.distance >= nextWay) {
            if (wants(Said.Distance)) waiting.addLast(speech.distance(nextWay))
            wayStep = stepOf(now, settings.unit)
            nextWay = (kotlin.math.floor(now.distance / wayStep + 1e-6) + 1) * wayStep
        }
        if (battery / 10 < batterySaid) {
            batterySaid = battery / 10
            if (wants(Said.Battery)) waiting.addLast(speech.battery(battery))
        }
        if (waiting.isEmpty() && time - speedSaidMs > SPEED_STEP_MS && now.speed > 1.5f && wants(Said.Speed)) waiting.addLast(speech.speed(now.speed))
        if (time < quietUntilMs) return null
        val next = waiting.removeFirstOrNull() ?: return null
        // What could not be said in time is no news any more.
        while (waiting.size > 2) waiting.removeLast()
        quietUntilMs = time + PAUSE_MS
        speedSaidMs = time
        return next
    }

    private var runStartWay = 0.0

    /** Steps for the distance, so that a car does not hear one every half a minute. */
    private fun stepOf(now: LiveState, unit: SpeedUnit): Double {
        val metres = if (unit.metric) 1000.0 else 1609.344
        val step = listOf(1, 2, 5, 10, 20, 50).firstOrNull { it * metres / now.averageMoving.coerceAtLeast(1f) >= WAY_MS / 1000 } ?: 100
        return step * metres
    }

    private companion object {
        const val PAUSE_MS = 6_000L
        const val MAX_STEP_MS = 20_000L
        const val SPEED_STEP_MS = 60_000L
        const val WAY_MS = 180_000L
    }
}
