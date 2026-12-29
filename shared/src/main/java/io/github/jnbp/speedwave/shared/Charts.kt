package io.github.jnbp.speedwave.shared

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import io.github.jnbp.speedwave.core.Curve
import io.github.jnbp.speedwave.core.SpeedUnit
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

/** The area under a curve of speeds, through soft bends, from the ground up. */
internal fun hill(speeds: List<Float>, left: Float, width: Float, ground: Float, perSpeed: Float, close: Boolean = true): Path {
    val path = Path()
    if (speeds.isEmpty()) return path
    val step = width / (speeds.size - 1).coerceAtLeast(1)
    fun y(i: Int) = ground - speeds[i] * perSpeed
    if (close) {
        path.moveTo(left, ground)
        path.lineTo(left, y(0))
    } else path.moveTo(left, y(0))
    // The slope at a point follows its neighbours, but lies flat on peaks and in hollows: soft
    // bends that never rise above what was measured.
    fun slope(i: Int): Float {
        if (i == 0 || i == speeds.lastIndex) return 0f
        val before = y(i) - y(i - 1)
        val after = y(i + 1) - y(i)
        return if (before * after <= 0f) 0f else 2 * before * after / (before + after)
    }
    for (i in 1 until speeds.size) {
        val x0 = left + step * (i - 1)
        val x1 = left + step * i
        path.cubicTo(x0 + step / 3, y(i - 1) + slope(i - 1) / 3, x1 - step / 3, y(i) - slope(i) / 3, x1, y(i))
    }
    if (close) {
        path.lineTo(left + width, ground)
        path.close()
    }
    return path
}

/** Round steps for the lines of the chart: two or three of them below the top speed. */
fun gridSteps(top: Float): List<Int> {
    val step = listOf(1, 2, 5, 10, 20, 25, 50, 100).firstOrNull { top / it < 4f } ?: 200
    return generateSequence(step) { it + step }.takeWhile { it <= top }.toList()
}

/** 0 to 1 once, when something first shows: hills rise from the ground, numbers count up. */
@Composable
fun rememberGrowth(key: Any? = Unit, millis: Int = 900): Float {
    val growth = remember(key) { Animatable(0f) }
    LaunchedEffect(key) { growth.animateTo(1f, tween(millis, easing = FastOutSlowInEasing)) }
    return growth.value
}

class ChartText(val now: String, val fastest: (Int) -> String)

/**
 * The run going on in front of the fastest one: speed over time, both on one scale, so where the
 * front stands higher than the back at the dot you are faster than on your best run.
 */
@Composable
fun RunChart(
    current: Curve?,
    best: Curve?,
    unit: SpeedUnit,
    colors: SpeedColors,
    modifier: Modifier = Modifier,
    labels: ChartText? = null,
    labelSize: TextUnit = TextUnit.Unspecified,
    grid: Boolean = false,
    dot: Dp = 9.dp,
    headroom: Dp = 0.dp,
) {
    val measurer = rememberTextMeasurer(cacheSize = 16)
    val style = TextStyle(fontFamily = TextFont, fontWeight = FontWeight(600), fontSize = labelSize, color = colors.ink)
    Canvas(modifier) {
        val top = max(current?.max ?: 0f, best?.max ?: 0f).coerceAtLeast(1f)
        val seconds = max(best?.seconds ?: 0f, (current?.seconds ?: 0f) * 1.02f).coerceAtLeast(30f)
        val perSpeed = (size.height - headroom.toPx()) / top
        // Room for the dot at the edge.
        val perSecond = (size.width - dot.toPx() * 1.6f) / seconds
        if (best != null) drawPath(hill(best.speeds.asList(), 0f, best.seconds * perSecond, size.height, perSpeed), colors.back)
        if (grid) {
            for (value in gridSteps(top * unit.factor)) {
                val y = size.height - value / unit.factor * perSpeed
                drawLine(
                    colors.ink.copy(alpha = 0.35f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 6.dp.toPx())),
                )
                val text = measurer.measure(value.toString(), style.copy(fontWeight = FontWeight(500)))
                drawText(text, topLeft = Offset(size.width - text.size.width - 10.dp.toPx(), y - text.size.height))
            }
        }
        if (current != null) {
            val width = current.seconds * perSecond
            drawPath(hill(current.speeds.asList(), 0f, width, size.height, perSpeed), colors.front)
            val y = min(size.height - current.speeds.last() * perSpeed, size.height - dot.toPx() * 1.35f)
            drawLine(colors.mark, Offset(width, y), Offset(width, size.height), dot.toPx() / 3.5f)
            drawCircle(colors.front, dot.toPx() * 1.35f, Offset(width, y))
            drawCircle(colors.mark, dot.toPx(), Offset(width, y))
            if (labels != null) {
                val text = measurer.measure(labels.now, style)
                val right = width + dot.toPx() * 2
                val x = if (right + text.size.width < size.width) right else width - dot.toPx() * 2 - text.size.width
                // Above the hill it would otherwise be lost in.
                val from = ((x - dot.toPx()) / width * (current.speeds.size - 1)).toInt().coerceIn(0, current.speeds.size - 1)
                val hillTop = (from..current.speeds.lastIndex).minOf { size.height - current.speeds[it] * perSpeed }
                drawText(text, topLeft = Offset(x.coerceAtLeast(0f), min(y, hillTop) - text.size.height - 4.dp.toPx()))
            }
        }
        if (labels != null && best != null) {
            val text = measurer.measure(labels.fastest(best.number), style)
            val peak = best.speeds.indices.maxByOrNull { best.speeds[it] } ?: 0
            val x = best.seconds * perSecond * peak / (best.speeds.size - 1).coerceAtLeast(1)
            val left = (x - text.size.width / 2).coerceIn(12.dp.toPx(), max(12.dp.toPx(), size.width - text.size.width - 12.dp.toPx()))
            val base = size.height - best.max * perSpeed - 4.dp.toPx()
            // Behind a higher run going on, the words have no place of their own.
            val hidden = current != null && current.speeds.indices.any {
                val at = current.seconds * perSecond * it / (current.speeds.size - 1).coerceAtLeast(1)
                at >= left && at <= left + text.size.width && size.height - current.speeds[it] * perSpeed < base
            }
            if (!hidden) drawText(text, topLeft = Offset(left, base - text.size.height))
        }
    }
}

/** All runs of a session side by side, the fastest in [highlight]. */
@Composable
fun DayChart(
    runs: List<Curve>,
    unit: SpeedUnit,
    colors: SpeedColors,
    highlight: Color,
    labelOf: (Float) -> String,
    labelSize: TextUnit,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer(cacheSize = 24)
    val style = TextStyle(fontFamily = TextFont, fontWeight = FontWeight(600), fontSize = labelSize, color = colors.ink)
    val growth = rememberGrowth(runs, 1_100)
    Canvas(modifier) {
        if (runs.isEmpty()) return@Canvas
        val top = runs.maxOf { it.max }.coerceAtLeast(1f)
        val room = 22.dp.toPx()
        val perSpeed = (size.height - room) / top
        for (value in gridSteps(top * unit.factor)) {
            val y = size.height - value / unit.factor * perSpeed
            drawLine(
                colors.ink.copy(alpha = 0.3f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 6.dp.toPx())),
            )
        }
        val side = 12.dp.toPx()
        val gap = min(8.dp.toPx(), size.width / runs.size / 5)
        val slot = (size.width - 2 * side - gap * (runs.size - 1)) / runs.size
        val fastest = runs.indices.maxBy { runs[it].max }
        runs.forEachIndexed { i, run ->
            val left = side + i * (slot + gap)
            // One after the other, the last ones while the first still settle.
            val risen = (growth * 1.6f - 0.6f * i / runs.size).coerceIn(0f, 1f)
            drawPath(hill(run.speeds.asList(), left, slot, size.height, perSpeed * risen), if (i == fastest && runs.size > 1) highlight else colors.front)
            val text = measurer.measure(labelOf(run.max), style)
            // With many runs only the fastest keeps its number.
            if (i == fastest || text.size.width < slot + gap) {
                val peak = run.speeds.indices.maxByOrNull { run.speeds[it] } ?: 0
                val x = left + slot * peak / (run.speeds.size - 1).coerceAtLeast(1)
                drawText(
                    text,
                    topLeft = Offset(
                        (x - text.size.width / 2).coerceIn(0f, max(0f, size.width - text.size.width)),
                        size.height - run.max * perSpeed * risen - text.size.height - 2.dp.toPx(),
                    ),
                    alpha = risen * risen,
                )
            }
        }
    }
}

/** A small chart without words, for lists. */
@Composable
fun MiniChart(speeds: List<Float>, color: Color, modifier: Modifier = Modifier, top: Float = speeds.maxOrNull() ?: 1f) {
    val growth = rememberGrowth(millis = 700)
    Canvas(modifier) {
        if (speeds.size > 1) drawPath(hill(speeds, 0f, size.width, size.height, size.height * growth / top.coerceAtLeast(0.1f)), color)
    }
}

/** The outline alone, for the always-on screen: few lit pixels. */
@Composable
fun OutlineChart(speeds: List<Float>, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val top = (speeds.maxOrNull() ?: 0f).coerceAtLeast(0.1f)
        if (speeds.size > 1) {
            drawPath(
                hill(speeds, 0f, size.width, size.height, size.height * 0.95f / top, close = false), color,
                style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}

/** The way so far without a map below, for the watch. [trail]: lat and lon in turn. */
@Composable
fun TrailMap(trail: DoubleArray, line: Color, old: Color, dot: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) { trail(trail, line, old, dot) }
}

private fun DrawScope.trail(trail: DoubleArray, line: Color, old: Color, dot: Color) {
    val count = trail.size / 2
    if (count == 0) return
    var south = Double.MAX_VALUE
    var north = -Double.MAX_VALUE
    var west = Double.MAX_VALUE
    var east = -Double.MAX_VALUE
    for (i in 0 until count) {
        south = min(south, trail[2 * i])
        north = max(north, trail[2 * i])
        west = min(west, trail[2 * i + 1])
        east = max(east, trail[2 * i + 1])
    }
    val shrink = cos(Math.toRadians((north + south) / 2))
    val span = max((east - west) * shrink, north - south).coerceAtLeast(0.0004)
    val scale = size.minDimension / span
    fun point(i: Int) = Offset(
        (size.width / 2 + (trail[2 * i + 1] - (east + west) / 2) * shrink * scale).toFloat(),
        (size.height / 2 - (trail[2 * i] - (north + south) / 2) * scale).toFloat(),
    )
    for (i in 1 until count) {
        drawLine(if (i > count * 2 / 3) line else old, point(i - 1), point(i), 5.dp.toPx(), StrokeCap.Round)
    }
    drawCircle(Color.Black, 8.dp.toPx(), point(count - 1))
    drawCircle(dot, 6.dp.toPx(), point(count - 1))
}

/** The hills of a day as a plain path of the platform, for the picture to share. */
fun dayPaths(runs: List<Curve>, left: Float, width: Float, ground: Float, height: Float): List<android.graphics.Path> {
    if (runs.isEmpty()) return emptyList()
    val top = runs.maxOf { it.max }.coerceAtLeast(1f)
    val gap = min(16f, width / runs.size / 5)
    val slot = (width - gap * (runs.size - 1)) / runs.size
    return runs.mapIndexed { i, run -> hill(run.speeds.asList(), left + i * (slot + gap), slot, ground, height / top).asAndroidPath() }
}
