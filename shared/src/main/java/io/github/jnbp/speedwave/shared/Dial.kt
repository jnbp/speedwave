package io.github.jnbp.speedwave.shared

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as PictureCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import io.github.jnbp.speedwave.core.DialStyle
import io.github.jnbp.speedwave.core.scaleEnd
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/** Colours of dial and charts, taken from the Material You scheme of the device. */
data class SpeedColors(
    val ink: Color,
    /** Ticks up to the speed, the filled arc. */
    val accent: Color,
    /** Ticks above it. */
    val dim: Color,
    /** The fixed mark, the needle and the maximum. */
    val mark: Color,
    /** The disc behind the dial; transparent on the watch. */
    val disc: Color,
    /** The colour poured into the dial. */
    val fill: Color,
    /** The run going on. */
    val front: Color,
    /** The run it is compared with. */
    val back: Color,
)

/** Where the dial sits: a full circle on the watch, the top of a much bigger one on the phone. */
class DialPlace(val center: Offset, val radius: Float, val halfSweep: Float, val degreesOfScale: Float)

private fun DrawScope.at(place: DialPlace, radius: Float, degrees: Float): Offset {
    val angle = degrees * PI.toFloat() / 180f
    return Offset(place.center.x + radius * sin(angle), place.center.y - radius * cos(angle))
}

private fun DrawScope.tick(place: DialPlace, degrees: Float, from: Float, to: Float, color: Color, width: Float) =
    drawLine(color, at(place, from, degrees), at(place, to, degrees), width, StrokeCap.Round)

/** Before the first metre the dial already shows 0, 5, 10. */
private const val LEAST_SCALE = 30

/** The step between two numbers of the scale, in the unit shown. */
private fun majorStep(end: Float): Float = when {
    end <= 10 -> 1f
    end <= 20 -> 2f
    end <= 40 -> 5f
    end <= 100 -> 10f
    end <= 200 -> 20f
    else -> 50f
}

/**
 * @param speed and [max] in the unit shown
 * @param place where the circle lies in the canvas
 */
@Composable
fun Dial(
    speed: Float,
    max: Float,
    style: DialStyle,
    fill: Boolean,
    colors: SpeedColors,
    numberSize: TextUnit,
    thickness: Dp,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
    /** The dial runs up and back once, like a car when the key is turned. */
    sweep: Boolean = false,
    place: DrawScope.() -> DialPlace,
) {
    val soft = spring<Float>(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow)
    val shownSpeed by animateFloatAsState(speed, soft, label = "speed")
    val shownMax by animateFloatAsState(max, soft, label = "max")
    val end = scaleEnd(maxOf(max, speed)).coerceAtLeast(LEAST_SCALE).toFloat()
    val shownEnd by animateFloatAsState(end, spring(stiffness = Spring.StiffnessVeryLow), label = "scale")
    val swept = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (!sweep) return@LaunchedEffect
        swept.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
        swept.animateTo(0f, spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessVeryLow))
    }
    val measurer = rememberTextMeasurer(cacheSize = 32)
    val textStyle = numberStyle(numberSize, 400).copy(color = colors.ink)
    Canvas(modifier) {
        val now = maxOf(if (animate) shownSpeed else speed, swept.value * end * 0.9f)
        val top = if (animate) shownMax else max
        val scale = if (animate) shownEnd else end
        val where = place()
        val line = thickness.toPx()
        if (colors.disc.alpha > 0f) drawCircle(colors.disc, where.radius + line * 4, where.center)
        when (style) {
            DialStyle.Rotating -> rotating(where, now, top, scale, end, fill, colors, line, measurer, textStyle)
            DialStyle.Arc -> arc(where, now, top, scale, colors, line)
            DialStyle.Needle -> needle(where, now, top, scale, end, fill, colors, line, measurer, textStyle)
        }
    }
}

/** The scale turns under a fixed mark at the top. */
private fun DrawScope.rotating(
    place: DialPlace, speed: Float, max: Float, scale: Float, end: Float, fill: Boolean, colors: SpeedColors, line: Float,
    measurer: TextMeasurer, textStyle: androidx.compose.ui.text.TextStyle,
) {
    val perUnit = place.degreesOfScale / scale
    val major = majorStep(end)
    val minor = major / 10f
    val half = place.halfSweep
    if (fill) pour(place, maxOf(-speed * perUnit, -half), 0f, colors, line)
    val first = floor((speed - half / perUnit) / minor).toInt()
    val last = ((speed + half / perUnit) / minor).toInt() + 1
    for (i in first..last) {
        val degrees = (i * minor - speed) * perUnit
        if (abs(degrees) > half) continue
        val big = i % 10 == 0
        // Below zero there is nothing to read, only the ring going on, so the dial is whole at a standstill.
        val color = if (i < 0) colors.dim.copy(alpha = colors.dim.alpha * 0.45f) else if (degrees <= 0f) colors.accent else colors.dim
        tick(place, degrees, place.radius, place.radius - line * if (big && i >= 0) 7f else 4f, color, if (big && i >= 0) line * 2 else line)
        if (big && i >= 0) {
            // Numbers fade out towards the ends of the dial and next to the mark's own place stay clear of it.
            val edge = ((half - abs(degrees)) / 8f).coerceIn(0f, 1f)
            number(place, degrees, line * 9f, label(i * minor), edge, measurer, textStyle)
        }
    }
    val maxAt = (max - speed) * perUnit
    if (max > 0f && maxAt in 1f..half) tick(place, maxAt, place.radius, place.radius - line * 8f, colors.mark, line * 2.6f)
    tick(place, 0f, place.radius + line * 1.5f, place.radius - line * 9f, colors.mark, line * 2.2f)
}

/** Colour in the ring behind the ticks, stronger towards the speed. */
private fun DrawScope.pour(place: DialPlace, from: Float, to: Float, colors: SpeedColors, line: Float) {
    if (to - from < 0.5f) return
    val depth = line * 11f
    val radius = place.radius - depth / 2 + line * 1.5f
    val sweep = to - from
    // Turned so that the gradient starts where the colour does; one stroke, so there are no seams.
    rotate(from - 90f, place.center) {
        drawArc(
            Brush.sweepGradient(
                0f to colors.fill.copy(alpha = colors.fill.alpha * 0.15f),
                (sweep / 360f).coerceAtMost(1f) to colors.fill,
                1f to colors.fill,
                center = place.center,
            ),
            startAngle = 0f,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = Offset(place.center.x - radius, place.center.y - radius),
            size = Size(radius * 2, radius * 2),
            style = Stroke(depth),
        )
    }
}

private fun DrawScope.arc(place: DialPlace, speed: Float, max: Float, scale: Float, colors: SpeedColors, line: Float) {
    val half = place.halfSweep.coerceAtMost(112f)
    val width = line * 6.5f
    val radius = place.radius - width / 2
    fun angle(value: Float) = -half + 2 * half * (value / scale).coerceIn(0f, 1f)
    val corner = Offset(place.center.x - radius, place.center.y - radius)
    val size = Size(radius * 2, radius * 2)
    val now = angle(speed)
    val gap = width / radius * 180f / PI.toFloat() * 1.35f
    if (now + gap < half) {
        drawArc(colors.dim, now + gap - 90f, half - now - gap, false, corner, size, style = Stroke(width, cap = StrokeCap.Round))
    }
    drawArc(colors.accent, -half - 90f, (now + half).coerceAtLeast(0.1f), false, corner, size, style = Stroke(width, cap = StrokeCap.Round))
    if (max > speed) tick(place, angle(max), place.radius - line, place.radius - width + line, colors.mark, line * 2.4f)
}

private fun DrawScope.needle(
    place: DialPlace, speed: Float, max: Float, scale: Float, end: Float, fill: Boolean, colors: SpeedColors, line: Float,
    measurer: TextMeasurer, textStyle: androidx.compose.ui.text.TextStyle,
) {
    val half = place.halfSweep.coerceAtMost(112f)
    fun angle(value: Float) = -half + 2 * half * (value / scale).coerceIn(0f, 1f)
    if (fill) pour(place, -half, angle(speed), colors, line)
    val major = majorStep(end)
    val count = (scale / major * 5).roundToInt()
    for (i in 0..count) {
        val value = i * major / 5
        val big = i % 5 == 0
        tick(place, angle(value), place.radius, place.radius - line * if (big) 7f else 4f, if (value <= speed) colors.accent else colors.dim, if (big) line * 2 else line)
        if (i % 10 == 0) number(place, angle(value), line * 9f, label(value), 1f, measurer, textStyle)
    }
    if (max > 0f) tick(place, angle(max), place.radius, place.radius - line * 8f, colors.mark.copy(alpha = 0.6f), line * 1.6f)
    tick(place, angle(speed), place.radius - line, place.radius - line * 18f, colors.mark, line * 3.2f)
}

private fun label(value: Float) = value.roundToInt().toString()

private fun DrawScope.number(
    place: DialPlace, degrees: Float, depth: Float, text: String, alpha: Float, measurer: TextMeasurer, style: androidx.compose.ui.text.TextStyle,
) {
    if (alpha <= 0f) return
    val laid = measurer.measure(text, style)
    rotate(degrees, place.center) {
        drawText(laid, topLeft = Offset(place.center.x - laid.size.width / 2f, place.center.y - place.radius + depth), alpha = alpha)
    }
}

/** The round dial of the watch: [rim] keeps the edge free for the curved clock. */
fun roundPlace(rim: Dp = 0.dp): DrawScope.() -> DialPlace = {
    DialPlace(center, size.minDimension / 2 - 2.dp.toPx() - rim.toPx(), 116f, 320f)
}

/**
 * The dial of the app as a picture, for a tile, which cannot draw by itself: standing at [speed],
 * with [number], and [caption] and [note] below. [px]: width and height of the round display.
 */
fun dialPicture(
    context: Context, px: Int, density: Float, speed: Float, style: DialStyle, fill: Boolean, colors: SpeedColors,
    number: String, caption: String, note: String,
): Bitmap {
    val image = ImageBitmap(px, px)
    val scale = Density(density)
    val measurer = TextMeasurer(createFontFamilyResolver(context), scale, LayoutDirection.Ltr, 0)
    CanvasDrawScope().draw(scale, LayoutDirection.Ltr, PictureCanvas(image), Size(px.toFloat(), px.toFloat())) {
        val end = scaleEnd(speed).coerceAtLeast(LEAST_SCALE).toFloat()
        val line = px * 0.0105f
        val whole = roundPlace()
        val place = whole()
        val digits = numberStyle((px * 0.064f).toSp(), 400).copy(color = colors.ink)
        when (style) {
            DialStyle.Rotating -> rotating(place, speed, speed, end, end, fill, colors, line, measurer, digits)
            DialStyle.Arc -> arc(place, speed, speed, end, colors, line)
            DialStyle.Needle -> needle(place, speed, speed, end, end, fill, colors, line, measurer, digits)
        }
        fun centred(text: String, top: Float, what: androidx.compose.ui.text.TextStyle) {
            val laid = measurer.measure(text, what, maxLines = 1, softWrap = false)
            drawText(laid, topLeft = Offset((size.width - laid.size.width) / 2, px * top))
        }
        // As big as fits between the numbers of the scale.
        var share = 0.3f
        fun big() = numberStyle((px * share).toSp()).copy(color = colors.ink)
        while (share > 0.12f && measurer.measure(number, big(), maxLines = 1, softWrap = false).size.width > px * 0.46f) share -= 0.01f
        centred(number, 0.405f - share / 2, big())
        val small = androidx.compose.ui.text.TextStyle(fontFamily = TextFont, fontWeight = FontWeight(600), fontSize = (px * 0.07f).toSp())
        centred(caption, 0.53f, small.copy(color = colors.mark))
        centred(note, 0.61f, small.copy(color = colors.ink, fontWeight = FontWeight(500)))
    }
    return image.asAndroidBitmap()
}
