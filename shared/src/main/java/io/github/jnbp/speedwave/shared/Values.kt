package io.github.jnbp.speedwave.shared

import android.content.res.Resources
import androidx.annotation.StringRes
import io.github.jnbp.speedwave.core.BuzzLevel
import io.github.jnbp.speedwave.core.BuzzWhere
import io.github.jnbp.speedwave.core.DialStyle
import io.github.jnbp.speedwave.core.LiveState
import io.github.jnbp.speedwave.core.MainView
import io.github.jnbp.speedwave.core.Metric
import io.github.jnbp.speedwave.core.Mode
import io.github.jnbp.speedwave.core.Profile
import io.github.jnbp.speedwave.core.Settings
import io.github.jnbp.speedwave.core.SpeedFormat
import io.github.jnbp.speedwave.core.SpeedUnit
import io.github.jnbp.speedwave.core.Tally
import io.github.jnbp.speedwave.core.TrackPoint
import io.github.jnbp.speedwave.core.VoiceLevel
import io.github.jnbp.speedwave.core.VoiceWhere
import io.github.jnbp.speedwave.core.accelerationMs
import kotlin.math.abs

@get:StringRes
val Metric.label: Int
    get() = when (this) {
        Metric.Max -> R.string.maximum
        Metric.AverageMoving -> R.string.average_moving
        Metric.AverageTotal -> R.string.average_total
        Metric.Distance -> R.string.distance
        Metric.Duration -> R.string.duration
        Metric.Descent -> R.string.descent
        Metric.Speed -> R.string.live_speed
        Metric.Battery -> R.string.battery
    }

@get:StringRes
val Profile.label: Int
    get() = when (this) {
        Profile.None -> R.string.profile_none
        Profile.Snow -> R.string.profile_snow
        Profile.Skateboard -> R.string.profile_skateboard
        Profile.Bike -> R.string.profile_bike
        Profile.MountainBike -> R.string.profile_mtb
        Profile.Run -> R.string.profile_run
        Profile.Car -> R.string.profile_car
    }

@get:StringRes
val Mode.label: Int
    get() = when (this) {
        Mode.All -> R.string.mode_all
        Mode.Descents -> R.string.mode_descents
        Mode.Laps -> R.string.mode_laps
        Mode.Sprint -> R.string.mode_sprint
    }

@get:StringRes
val Mode.text: Int
    get() = when (this) {
        Mode.All -> R.string.mode_all_text
        Mode.Descents -> R.string.mode_descents_text
        Mode.Laps -> R.string.mode_laps_text
        Mode.Sprint -> R.string.mode_sprint_text
    }

@get:StringRes
val BuzzLevel.label: Int
    get() = when (this) {
        BuzzLevel.Soft -> R.string.buzz_soft
        BuzzLevel.Strong -> R.string.buzz_strong
        BuzzLevel.Fierce -> R.string.buzz_fierce
    }

@get:StringRes
val BuzzWhere.label: Int
    get() = when (this) {
        BuzzWhere.Watch -> R.string.watch
        BuzzWhere.Phone -> R.string.phone
        BuzzWhere.Both -> R.string.both
    }

@get:StringRes
val VoiceLevel.label: Int
    get() = when (this) {
        VoiceLevel.Off -> R.string.off
        VoiceLevel.Low -> R.string.voice_low
        VoiceLevel.Middle -> R.string.voice_middle
        VoiceLevel.High -> R.string.voice_high
    }

/** What a level adds, in a few words. */
@get:StringRes
val VoiceLevel.text: Int
    get() = when (this) {
        VoiceLevel.Off -> R.string.voice_off_text
        VoiceLevel.Low -> R.string.voice_low_text
        VoiceLevel.Middle -> R.string.voice_middle_text
        VoiceLevel.High -> R.string.voice_high_text
    }

@get:StringRes
val VoiceWhere.label: Int
    get() = when (this) {
        VoiceWhere.Auto -> R.string.still_auto
        VoiceWhere.Phone -> R.string.phone
        VoiceWhere.Watch -> R.string.watch
    }

/** Where one is right now, in the words of the mode: "Run 4", "Lap 6", "Uphill". */
fun partText(resources: Resources, state: LiveState): String = when {
    state.onLift -> resources.getString(if (state.profile == Profile.Snow) R.string.lift else R.string.uphill)
    state.counting.mode == Mode.Descents -> resources.getString(R.string.descent_number, state.runNumber)
    state.counting.mode == Mode.Laps -> if (state.tally.laps == 0) resources.getString(R.string.first_lap) else resources.getString(R.string.lap_number, state.tally.laps + 1)
    state.counting.mode == Mode.Sprint -> resources.getString(R.string.attempt_number, state.tally.sprints + 1)
    else -> resources.getString(R.string.run, state.runNumber)
}

/** The line below the speed in the notification. */
internal fun noticeLine(resources: Resources, state: LiveState, format: SpeedFormat): String {
    val top = "${resources.getString(R.string.max_short)} ${format.fine(state.max)}"
    val best = when {
        state.counting.mode == Mode.Laps && state.tally.bestLapMs > 0 -> resources.getString(R.string.best_short, SpeedFormat.lap(state.tally.bestLapMs))
        state.counting.mode == Mode.Sprint && state.tally.bestSprintMs > 0 ->
            resources.getString(R.string.best_short, resources.getString(R.string.seconds_short, SpeedFormat.lap(state.tally.bestSprintMs)))
        else -> format.distance(state.distance)
    }
    return "$top · $best · ${partText(resources, state)}"
}

/** Ahead or behind: "−1.4 s". */
fun deltaText(resources: Resources, ms: Long): String =
    if (ms == Tally.UNKNOWN) "" else (if (ms < 0) "−" else "+") + resources.getString(R.string.seconds_short, SpeedFormat.lap(abs(ms)))

/** The speed to sprint to, from the setting or a measurement. */
fun targetText(state: LiveState, format: SpeedFormat): String = "${format.value(state.counting.target).let { kotlin.math.round(it).toInt() }} ${format.unit.label}"

@get:StringRes
val MainView.label: Int
    get() = when (this) {
        MainView.Dial -> R.string.view_dial
        MainView.Number -> R.string.view_number
        MainView.Curve -> R.string.view_curve
        MainView.Map -> R.string.view_map
    }

@get:StringRes
val DialStyle.label: Int
    get() = when (this) {
        DialStyle.Rotating -> R.string.dial_rotating
        DialStyle.Arc -> R.string.dial_arc
        DialStyle.Needle -> R.string.dial_needle
    }

/** A value of the measurement as text. [battery] in percent. */
fun Metric.text(state: LiveState, format: SpeedFormat, nowMs: Long, battery: Int): String = when (this) {
    Metric.Max -> format.fine(state.max)
    Metric.AverageMoving -> format.fine(state.averageMoving)
    Metric.AverageTotal -> format.fine(state.averageTotal)
    Metric.Distance -> format.distance(state.distance)
    Metric.Duration -> SpeedFormat.minutes(state.elapsedMs(nowMs))
    Metric.Descent -> format.height(state.descent)
    Metric.Speed -> format.live(state.speed)
    Metric.Battery -> "$battery %"
}

private fun minutesText(resources: Resources, minutes: Int) =
    if (minutes % 60 != 0) resources.getString(R.string.minutes, minutes) else resources.getString(R.string.hours, minutes / 60)

/** How long a measurement runs at most. */
fun limitText(resources: Resources, minutes: Int): String =
    if (minutes == 0) resources.getString(R.string.open_end) else if (minutes == Settings.DAY) resources.getString(R.string.whole_day) else minutesText(resources, minutes)

/** When a whole day ends: "until 17:00", or by hand. */
fun dayEndText(context: android.content.Context, minuteOfDay: Int): String =
    if (minuteOfDay < 0) context.getString(R.string.open_end) else context.getString(R.string.until, clockText(context, minuteOfDay))

/** The same for a start right now: a time that has passed today ends nothing. */
fun dayNowText(context: android.content.Context, minuteOfDay: Int): String =
    if (io.github.jnbp.speedwave.core.dayEndMs(System.currentTimeMillis(), minuteOfDay) > 0) dayEndText(context, minuteOfDay) else context.getString(R.string.until_i_stop)

fun clockText(context: android.content.Context, minuteOfDay: Int): String {
    val time = java.time.LocalDate.now().atTime(minuteOfDay / 60 % 24, minuteOfDay % 60).atZone(java.time.ZoneId.systemDefault())
    return android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date.from(time.toInstant()))
}

/** After how long a standstill the question comes. */
fun stillText(resources: Resources, minutes: Int): String = if (minutes == 0) resources.getString(R.string.still_auto) else minutesText(resources, minutes)

/** From which speed on it buzzes. */
fun warnText(resources: Resources, format: SpeedFormat, kmh: Int): String =
    if (kmh == 0) resources.getString(R.string.off) else "${format.live(kmh / 3.6f)} ${format.unit.label}"

/** The best times from a standstill, for the two highest round speeds reached: target in the unit shown, and ms. */
fun accelerations(points: List<TrackPoint>, unit: SpeedUnit): List<Pair<Int, Long>> {
    val targets = if (unit == SpeedUnit.Ms) listOf(5, 10, 20, 30) else listOf(20, 30, 50, 100, 200)
    return targets.mapNotNull { target -> accelerationMs(points, target / unit.factor)?.let { target to it } }.takeLast(2)
}

/** How long a start from tile or widget runs. */
fun quickText(resources: Resources, minutes: Int): String = if (minutes < 0) resources.getString(R.string.as_in_app) else limitText(resources, minutes)

/** The start button of tile and widget, with the time it runs. */
fun quickStartText(resources: Resources, minutes: Int): String =
    if (minutes == 0) resources.getString(R.string.start) else if (minutes == Settings.DAY) resources.getString(R.string.day_start) else resources.getString(R.string.start_for, limitText(resources, minutes))
