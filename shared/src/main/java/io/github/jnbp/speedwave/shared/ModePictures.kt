package io.github.jnbp.speedwave.shared

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import io.github.jnbp.speedwave.core.Leg
import io.github.jnbp.speedwave.core.Segment
import io.github.jnbp.speedwave.core.SegmentKind
import io.github.jnbp.speedwave.core.Tally
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

/** The mountain as it was ridden: dotted on the way up, solid on the way down with the top speed on it, and the dot where one is. */
@Composable
fun LegsPicture(legs: List<Leg>, colors: SpeedColors, labelOf: (Float) -> String, labelSize: TextUnit, line: Dp, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer(cacheSize = 12)
    val style = TextStyle(fontFamily = TextFont, fontWeight = FontWeight(650), fontSize = labelSize, color = colors.ink)
    Canvas(modifier) {
        if (legs.isEmpty()) return@Canvas
        val width = line.toPx()
        val high = legs.maxOf { max(it.from, it.to) }
        val low = legs.minOf { min(it.from, it.to) }
        val span = (high - low).coerceAtLeast(10f)
        val top = width * 2 + 4.dp.toPx()
        fun y(height: Float) = top + (high - height) / span * (size.height * 0.86f - top)
        val side = width * 2
        // A way that has only begun gets no more room than it needs.
        val slot = (size.width - 2 * side) / max(legs.size, 3)
        fun x(i: Int) = side + i * slot
        val ground = Path().apply {
            moveTo(x(0), size.height)
            lineTo(x(0), y(legs[0].from))
            legs.forEachIndexed { i, leg -> lineTo(x(i + 1), y(leg.to)) }
            lineTo(x(legs.size), size.height)
            close()
        }
        drawPath(ground, colors.back.copy(alpha = colors.back.alpha * 0.5f))
        legs.forEachIndexed { i, leg ->
            val a = Offset(x(i), y(leg.from))
            val b = Offset(x(i + 1), y(leg.to))
            if (leg.up) drawLine(colors.dim, a, b, width, StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(0.1f, width * 1.8f)))
            else {
                drawLine(colors.mark, a, b, width, StrokeCap.Round)
                val text = measurer.measure(labelOf(leg.max), style)
                if (text.size.width < slot * 1.4f) {
                    drawText(text, topLeft = Offset(((a.x + b.x) / 2 + width).coerceAtMost(size.width - text.size.width), ((a.y + b.y) / 2 - text.size.height - width).coerceAtLeast(0f)))
                }
            }
        }
        val end = Offset(x(legs.size), y(legs.last().to))
        drawCircle(colors.front, width * 1.4f, end)
    }
}

/** The track from above: the lap before in the background, the one going on in front, and how far ahead or behind one is. */
@Composable
fun LapPicture(trail: DoubleArray, lapFrom: Int, colors: SpeedColors, line: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val count = trail.size / 2
        if (count < 2) return@Canvas
        val lats = (0 until count).map { trail[2 * it] }
        val lons = (0 until count).map { trail[2 * it + 1] }
        val shrink = cos(Math.toRadians((lats.max() + lats.min()) / 2))
        val wide = ((lons.max() - lons.min()) * shrink).coerceAtLeast(0.0001)
        val tall = (lats.max() - lats.min()).coerceAtLeast(0.0001)
        val width = line.toPx()
        val room = Size(size.width - width * 3, size.height - width * 3)
        val scale = min(room.width / wide, room.height / tall)
        fun point(i: Int) = Offset(
            (size.width / 2 + (lons[i] - (lons.max() + lons.min()) / 2) * shrink * scale).toFloat(),
            (size.height / 2 - (lats[i] - (lats.max() + lats.min()) / 2) * scale).toFloat(),
        )
        fun path(from: Int, to: Int) = Path().apply {
            moveTo(point(from).x, point(from).y)
            for (i in from + 1..to) lineTo(point(i).x, point(i).y)
        }
        val split = lapFrom.coerceIn(0, count - 1)
        val stroke = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
        if (split > 0) drawPath(path(0, split), colors.back, style = stroke)
        if (count - 1 > split) drawPath(path(split, count - 1), colors.mark, style = stroke)
        // The line everything is counted from.
        if (split > 0) drawCircle(colors.ink, width * 0.55f, point(split), style = Stroke(width * 0.4f))
        drawCircle(colors.front, width * 0.95f, point(count - 1))
    }
}

/** Speed over time of the last attempt in front of the best one, up to the line of the target. */
@Composable
fun SprintPicture(tally: Tally, target: Float, targetLabel: String, colors: SpeedColors, labelSize: TextUnit, line: Dp, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer(cacheSize = 4)
    val style = TextStyle(fontFamily = TextFont, fontWeight = FontWeight(600), fontSize = labelSize, color = colors.ink)
    Canvas(modifier) {
        val width = line.toPx()
        val seconds = max(tally.bestSprint?.seconds ?: 0f, tally.lastSprint?.seconds ?: 0f).coerceAtLeast(4f)
        val top = max(target, max(tally.bestSprint?.max ?: 0f, tally.lastSprint?.max ?: 0f)) * 1.12f
        fun spot(second: Float, speed: Float) = Offset(width + second / seconds * (size.width - width * 4), size.height - width - speed / top * (size.height - width * 3))
        val goal = spot(0f, target).y
        drawLine(colors.ink.copy(alpha = 0.4f), Offset(0f, goal), Offset(size.width, goal), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 7.dp.toPx())))
        val text = measurer.measure(targetLabel, style)
        drawText(text, topLeft = Offset(0f, (goal - text.size.height - 2.dp.toPx()).coerceAtLeast(0f)))
        fun draw(curve: io.github.jnbp.speedwave.core.Curve, color: Color): Offset {
            val path = Path()
            var end = Offset.Zero
            curve.speeds.forEachIndexed { i, speed ->
                end = spot(curve.seconds * i / (curve.speeds.size - 1).coerceAtLeast(1), speed)
                if (i == 0) path.moveTo(end.x, end.y) else path.lineTo(end.x, end.y)
            }
            drawPath(path, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
            return end
        }
        tally.bestSprint?.let { draw(it, colors.back) }
        tally.lastSprint?.let { drawCircle(colors.front, width * 1.3f, draw(it, colors.mark)) }
        drawLine(colors.dim, Offset(0f, size.height - width / 2), Offset(size.width, size.height - width / 2), 2.dp.toPx(), StrokeCap.Round)
    }
}

/** A whole day in one bar: riding, ways up, and breaks in between. */
@Composable
fun DayStrip(parts: List<Segment>, startMs: Long, endMs: Long, run: Color, lift: Color, rest: Color, modifier: Modifier = Modifier) {
    val growth = rememberGrowth(startMs, 1_000)
    Canvas(modifier) {
        val length = (endMs - startMs).coerceAtLeast(1).toFloat()
        val radius = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
        drawRoundRect(rest, size = size, cornerRadius = radius)
        parts.forEach { part ->
            val from = (part.startMs - startMs) / length * size.width
            val wide = ((part.endMs - part.startMs) / length * size.width).coerceAtLeast(3.dp.toPx())
            if (from > growth * size.width) return@forEach
            val up = part.kind == SegmentKind.Lift
            val tall = size.height * if (up) 0.42f else 1f
            drawRoundRect(if (up) lift else run, Offset(from, (size.height - tall) / 2), Size(min(wide, growth * size.width - from), tall), androidx.compose.ui.geometry.CornerRadius(min(wide, tall) / 2))
        }
    }
}
