package io.github.jnbp.speedwave.shared

import android.content.res.Resources
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import io.github.jnbp.speedwave.core.Settings
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** A wheel to be turned by crown or finger: it runs softly, comes to rest on a choice, and clicks at every one. */
@Stable
class WheelState(val count: Int, start: Int, private val fine: Boolean = false) {
    private val at = Animatable(start.toFloat())
    private var goal by mutableFloatStateOf(start.toFloat())

    /** Under the finger: the wheel sticks to it instead of running after it. */
    var held by mutableStateOf(false)
        private set
    private var speed = 0f

    /** Jumps to 1 at every choice and swings back. */
    private val hit = Animatable(0f)
    val kick: Float get() = hit.value

    /** Where the wheel stands right now, between two choices while it runs. */
    val position: Float get() = at.value
    val index: Int get() = goal.roundToInt().coerceIn(0, count - 1)

    /** Turned by a part of a choice. */
    fun turn(by: Float) {
        goal = (goal + by).coerceIn(-0.35f, count - 0.65f)
    }

    /** Pulled along by a finger; past the ends it gives way only a little. */
    fun pull(by: Float) {
        // Caught while it still runs: on from where it is seen.
        if (!held) goal = at.value
        held = true
        val free = goal in 0f..count - 1f
        goal = (goal + if (free) by else by * 0.3f).coerceIn(-0.4f, count - 0.6f)
    }

    /** Let go with a swing, in choices per second: it runs out and comes to rest on a choice. */
    fun fling(swing: Float) {
        speed = swing
        goal = (goal + (swing * 0.14f).coerceIn(-6f, 6f)).roundToInt().coerceIn(0, count - 1).toFloat()
        held = false
    }

    /** Let go: on to the nearest choice. */
    fun settle() {
        goal = index.toFloat()
    }

    fun go(to: Int) {
        held = false
        goal = to.coerceIn(0, count - 1).toFloat()
    }

    /** Runs after the goal for as long as the wheel is on the screen. */
    internal suspend fun run() = snapshotFlow { goal to held }.collectLatest { (to, holding) ->
        val swing = speed
        speed = 0f
        when {
            holding -> at.snapTo(to)
            // No faster than the way allows, so it does not run past its choice.
            swing != 0f -> (abs(to - at.value) * 9f).let { most -> at.animateTo(to, spring(dampingRatio = 0.95f, stiffness = 100f), initialVelocity = swing.coerceIn(-most, most)) }
            // Where every line is felt, it must not swing over them.
            else -> at.animateTo(to, spring(dampingRatio = if (fine) 0.88f else 0.62f, stiffness = 260f))
        }
    }

    internal suspend fun click(onClick: () -> Unit) =
        snapshotFlow { at.value.roundToInt() }.distinctUntilChanged().drop(1).collect { onClick() }

    /** Every line is felt: the small ones softly, a choice firmly. */
    internal suspend fun notches(onNotch: (choice: Boolean) -> Unit) {
        var last = (at.value * PARTS).roundToInt()
        snapshotFlow { (at.value * PARTS).roundToInt() }.collect { now ->
            if (now == last) return@collect
            // Fast turns skip lines from one frame to the next, a choice is never lost.
            val passed = if (now > last) last + 1..now else now..<last
            last = now
            onNotch(passed.any { it % PARTS == 0 })
        }
    }

    internal suspend fun swing() = snapshotFlow { at.value.roundToInt() }.distinctUntilChanged().drop(1).collectLatest {
        hit.snapTo(1f)
        hit.animateTo(0f, spring(dampingRatio = 0.42f, stiffness = 500f))
    }
}

/** With [fine] every small line is felt, not only the choices. */
@Composable
fun rememberWheel(count: Int, start: Int, fine: Boolean = false): WheelState {
    val state = remember(count) { WheelState(count, start, fine) }
    LaunchedEffect(state) { state.run() }
    LaunchedEffect(state) { if (fine) state.notches(Buzz::notch) else state.click(Buzz::click) }
    if (fine) LaunchedEffect(state) { state.swing() }
    return state
}

/** The number on the wheel: "15", "1", "∞". */
fun wheelNumber(resources: Resources, minutes: Int): String = when {
    minutes == 0 -> "∞"
    minutes == Settings.DAY -> resources.getString(R.string.day_short)
    minutes >= 60 -> (minutes / 60).toString()
    else -> minutes.toString()
}

/** What the number stands for. */
fun wheelUnit(resources: Resources, minutes: Int): String = when {
    minutes == 0 -> resources.getString(R.string.until_i_stop)
    minutes == Settings.DAY -> ""
    minutes == 60 -> resources.getString(R.string.hour_word)
    minutes > 60 -> resources.getString(R.string.hours_word)
    else -> resources.getString(R.string.minutes_word)
}

/** Nearest choice to a value that is no longer among them. */
fun nearest(choices: List<Int>, value: Int): Int = choices.indices.minByOrNull { abs(choices[it] - value) } ?: 0

/** The wheel round the edge of the watch, under a fixed mark at the top; [day] (0 to 1) lets it go for the arc of the day. */
fun DrawScope.roundWheel(at: Float, labels: List<String>, colors: SpeedColors, measurer: TextMeasurer, style: TextStyle, day: Float) {
    val radius = size.minDimension / 2
    val unit = radius / 100f
    fun point(r: Float, degrees: Float): Offset {
        val angle = Math.toRadians(degrees.toDouble())
        return Offset(center.x + r * unit * sin(angle).toFloat(), center.y - r * unit * cos(angle).toFloat())
    }
    for (i in 0..(labels.size - 1) * PARTS) {
        val degrees = (i / PARTS.toFloat() - at) * STEP
        if (abs(degrees) > EDGE) continue
        val big = i % PARTS == 0
        val seen = ((EDGE - abs(degrees)) / 26f).coerceAtMost(1f) * (1f - day)
        if (seen <= 0.01f) continue
        val near = (1f - abs(degrees) / 20f).coerceAtLeast(0f)
        drawLine(
            (if (degrees <= 1f) colors.accent else colors.dim).let { it.copy(alpha = it.alpha * seen) },
            point(96f, degrees), point((if (big) 81f else 88f) - near * 5f, degrees), (if (big) 4f else 2.4f) * unit, StrokeCap.Round,
        )
        if (big && abs(degrees) > 17f) {
            val laid = measurer.measure(labels[i / PARTS], style)
            val spot = point(71f, degrees)
            rotate(degrees, spot) { drawText(laid, topLeft = Offset(spot.x - laid.size.width / 2f, spot.y - laid.size.height / 2f), alpha = seen) }
        }
    }
    if (day < 1f) drawLine(colors.mark.copy(alpha = 1f - day), point(99f, 0f), point(80f, 0f), 5.5f * unit, StrokeCap.Round)
}

/** The same wheel seen from the front, across the phone: [spacing] pixels from one choice to the next. The lines rise in a wave under the mark, and [kick] lets it jump. */
fun DrawScope.flatWheel(at: Float, labels: List<String>, spacing: Float, ink: Color, mark: Color, measurer: TextMeasurer, style: TextStyle, kick: Float = 0f) {
    val middle = size.width / 2
    val unit = density
    for (i in 0..(labels.size - 1) * PARTS) {
        val away = (i / PARTS.toFloat() - at) * spacing
        // Bent away to both sides, like a wheel lying on its side.
        val turn = away / (size.width * 0.62f)
        if (abs(turn) > 1.45f) continue
        val x = middle + sin(turn) * size.width * 0.62f
        val depth = cos(turn)
        if (x < -40f || x > size.width + 40f) continue
        val big = i % PARTS == 0
        // How close to the mark: a soft bell, one choice wide to each side.
        val close = (1f - abs(away) / (spacing * 1.05f)).coerceAtLeast(0f)
        val wave = close * close * (3f - 2f * close)
        val foot = 40 * unit + (1 - depth) * 10 * unit
        val alpha = (depth * depth * 0.85f).coerceIn(0f, 1f)
        val color = lerp(ink, mark, wave * 0.3f)
        val high = (if (big) 18f else 10f) + wave * (if (big) 14f else 12f)
        drawLine(color.copy(alpha = alpha * if (big) 0.95f else 0.5f + 0.4f * wave), Offset(x, foot - high * unit), Offset(x, foot), (if (big) 3.4f else 2f) * unit, StrokeCap.Round)
        if (big) {
            val laid = measurer.measure(labels[i / PARTS], style)
            val spot = Offset(x, foot + 8 * unit + laid.size.height / 2f)
            scale(1f + 0.3f * wave, spot) {
                drawText(laid, color = ink, topLeft = Offset(spot.x - laid.size.width / 2f, spot.y - laid.size.height / 2f), alpha = (alpha * (0.55f + 0.6f * wave)).coerceAtMost(1f))
            }
        }
    }
    drawLine(mark, Offset(middle, (5 - 4 * kick) * unit), Offset(middle, 40 * unit), (5 + 2 * kick).coerceAtLeast(3f) * unit, StrokeCap.Round)
}

private const val PARTS = 5
private const val STEP = 34f
private const val EDGE = 128f
