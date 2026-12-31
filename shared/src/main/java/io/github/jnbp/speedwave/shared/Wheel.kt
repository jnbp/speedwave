package io.github.jnbp.speedwave.shared

import android.content.res.Resources
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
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
class WheelState(val count: Int, start: Int) {
    private val at = Animatable(start.toFloat())
    private var goal by mutableFloatStateOf(start.toFloat())

    /** Where the wheel stands right now, between two choices while it runs. */
    val position: Float get() = at.value
    val index: Int get() = goal.roundToInt().coerceIn(0, count - 1)

    /** Turned by a part of a choice. */
    fun turn(by: Float) {
        goal = (goal + by).coerceIn(-0.35f, count - 0.65f)
    }

    /** Let go: on to the nearest choice. */
    fun settle() {
        goal = index.toFloat()
    }

    fun go(to: Int) {
        goal = to.coerceIn(0, count - 1).toFloat()
    }

    /** Runs after the goal for as long as the wheel is on the screen. */
    internal suspend fun run() = snapshotFlow { goal }.collectLatest { at.animateTo(it, spring(dampingRatio = 0.62f, stiffness = 260f)) }

    internal suspend fun click(onClick: () -> Unit) =
        snapshotFlow { at.value.roundToInt() }.distinctUntilChanged().drop(1).collect { onClick() }
}

@Composable
fun rememberWheel(count: Int, start: Int): WheelState {
    val state = remember(count) { WheelState(count, start) }
    LaunchedEffect(state) { state.run() }
    LaunchedEffect(state) { state.click(Buzz::click) }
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

/** The same wheel seen from the front, across the phone: [spacing] pixels from one choice to the next. */
fun DrawScope.flatWheel(at: Float, labels: List<String>, spacing: Float, ink: Color, mark: Color, measurer: TextMeasurer, style: TextStyle) {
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
        val near = (1f - abs(away) / (spacing * 0.6f)).coerceAtLeast(0f)
        val top = 6 * unit + (1 - depth) * 16 * unit
        val alpha = (depth * depth * 0.85f).coerceIn(0f, 1f)
        drawLine(ink.copy(alpha = alpha * if (big) 0.95f else 0.5f), Offset(x, top), Offset(x, top + (if (big) 18f + near * 6f else 10f) * unit), (if (big) 3.4f else 2f) * unit, StrokeCap.Round)
        if (big) {
            val laid = measurer.measure(labels[i / PARTS], style)
            drawText(laid, color = ink, topLeft = Offset(x - laid.size.width / 2f, top + 28 * unit), alpha = alpha * (0.55f + 0.45f * near))
        }
    }
    drawLine(mark, Offset(middle, 2 * unit), Offset(middle, 30 * unit), 5 * unit, StrokeCap.Round)
}

private const val PARTS = 5
private const val STEP = 34f
private const val EDGE = 128f
