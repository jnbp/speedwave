package io.github.jnbp.speedwave.shared

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** The sky over a whole day: the sun is pulled to the time at which it ends, and the sky goes with it. */
object Sky {
    /** Noon to half past eleven at night, in minutes. */
    const val FROM = 12 * 60
    const val TO = 23 * 60 + 30
    private const val HALF = 104f

    private class Look(val hour: Float, val top: Color, val foot: Color)

    private val looks = listOf(
        Look(12f, Color(0xFF3E74C8), Color(0xFFA4C8F4)),
        Look(16f, Color(0xFF4262B2), Color(0xFFF0C49C)),
        Look(18f, Color(0xFF563A7C), Color(0xFFF29668)),
        Look(20f, Color(0xFF1E1C48), Color(0xFF7A4474)),
        Look(23.5f, Color(0xFF090C22), Color(0xFF222652)),
    )

    fun colors(minute: Float): Pair<Color, Color> {
        val hour = minute / 60f
        val next = looks.indexOfFirst { it.hour > hour }.let { if (it < 0) looks.lastIndex else it.coerceAtLeast(1) }
        val a = looks[next - 1]
        val b = looks[next]
        val share = ((hour - a.hour) / (b.hour - a.hour)).coerceIn(0f, 1f)
        return lerp(a.top, b.top, share) to lerp(a.foot, b.foot, share)
    }

    private fun angle(minute: Float) = -HALF + (minute - FROM) / (TO - FROM) * 2 * HALF

    /** The quarter of an hour nearest to where the sky was touched. */
    fun minuteAt(touch: Offset, center: Offset): Int {
        val degrees = (atan2(touch.x - center.x, center.y - touch.y) * 180f / PI.toFloat()).coerceIn(-HALF, HALF)
        return step(FROM + (degrees + HALF) / (2 * HALF) * (TO - FROM))
    }

    fun step(minute: Float): Int = ((minute / 15f).roundToInt() * 15).coerceIn(FROM, TO)

    /**
     * Sky, stars, the arc of the day and the sun (late the moon) at [minute]. [time] in seconds lets
     * the stars twinkle; [alpha] fades all of it in. With [sunAt] the sun stands there, without an arc; else the arc is [radius] round [center], [line] wide.
     */
    fun DrawScope.sky(minute: Float, time: Float, center: Offset, radius: Float, line: Float, alpha: Float = 1f, shade: Float = 0f, disc: Boolean = false, sunAt: Offset? = null) {
        val (top, foot) = colors(minute)
        val brush = Brush.verticalGradient(listOf(top, foot))
        if (disc) drawCircle(brush, size.minDimension / 2, alpha = alpha) else drawRect(brush, alpha = alpha)
        if (shade > 0f) { if (disc) drawCircle(Color.Black, size.minDimension / 2, alpha = shade * alpha) else drawRect(Color.Black, alpha = shade * alpha) }
        val night = ((minute / 60f - 18.5f) / 3f).coerceIn(0f, 1f) * alpha
        if (night > 0f) {
            for (i in 0 until 28) {
                val spot = Offset((i * 73 % 286) / 286f * size.width, (20 + i * 47 % 300) / 440f * size.height)
                drawCircle(Color.White, (0.8f + i % 3 * 0.5f) * density, spot, alpha = night * (0.45f + 0.4f * sin(time * 1.6f + i)))
            }
        }
        fun arc(to: Float, color: Color, width: Float) = drawArc(
            color, -HALF - 90f, (to + HALF).coerceAtLeast(0.5f), false, Offset(center.x - radius, center.y - radius), Size(radius * 2, radius * 2),
            style = Stroke(width, cap = StrokeCap.Round),
        )
        val now = angle(minute.coerceIn(FROM.toFloat(), TO.toFloat()))
        if (sunAt == null) {
            arc(HALF, Color.White.copy(alpha = 0.28f * alpha), line * 0.8f)
            arc(now, Color(0xFFFFE6C4).copy(alpha = alpha), line)
        }
        val radians = now * PI.toFloat() / 180f
        val sun = sunAt ?: Offset(center.x + radius * sin(radians), center.y - radius * cos(radians))
        val glow = line * (6.6f + 0.5f * sin(time * 1.4f))
        drawCircle(Brush.radialGradient(listOf(Color(0xBFFFF3DC), Color(0x00FFF3DC)), sun, glow), glow, sun, alpha = alpha)
        if (minute / 60f > 20.2f) {
            drawCircle(Color(0xFFE9ECFA), line * 2.4f, sun, alpha = alpha)
            drawCircle(Color(0xFFC6CCE6), line * 0.6f, sun + Offset(-line * 0.75f, -line * 0.45f), alpha = alpha)
            drawCircle(Color(0xFFC6CCE6), line * 0.45f, sun + Offset(line * 0.9f, line * 0.75f), alpha = alpha)
        } else drawCircle(Color(0xFFFFF3DC), line * 2.5f, sun, alpha = alpha)
    }
}
