package io.github.jnbp.speedwave.shared

import android.content.res.Resources
import androidx.annotation.StringRes
import io.github.jnbp.speedwave.core.DialStyle
import io.github.jnbp.speedwave.core.LiveState
import io.github.jnbp.speedwave.core.MainView
import io.github.jnbp.speedwave.core.Metric
import io.github.jnbp.speedwave.core.Profile
import io.github.jnbp.speedwave.core.SpeedFormat
import io.github.jnbp.speedwave.core.SpeedUnit
import io.github.jnbp.speedwave.core.TrackPoint
import io.github.jnbp.speedwave.core.accelerationMs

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
        Profile.Run -> R.string.profile_run
        Profile.Car -> R.string.profile_car
    }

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
fun limitText(resources: Resources, minutes: Int): String = if (minutes == 0) resources.getString(R.string.open_end) else minutesText(resources, minutes)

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
    if (minutes == 0) resources.getString(R.string.start) else resources.getString(R.string.start_for, limitText(resources, minutes))
