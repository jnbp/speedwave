package io.github.jnbp.speedwave.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jnbp.speedwave.R
import io.github.jnbp.speedwave.shared.TextFont

/** The speed of a ride still to come, drawn for a page [WIDE] wide and [HIGH] high; its top is the maximum. */
private const val RIDE = "M0 200C40 196 58 164 92 156S140 176 166 126S206 12 240 12S292 120 322 134S366 164 390 160"
private const val HILLS = "M0 228C60 212 96 200 140 206S230 176 270 186S350 212 390 202"
private const val WIDE = 390f
private const val HIGH = 250f
private val PEAK = Offset(240f, 12f)

/** In place of the list as long as there is no ride: the landscape the first one will draw. */
@Composable
fun FirstRide(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val ground = LocalGround.current.color
    val drawn = remember { Animatable(0f) }
    LaunchedEffect(Unit) { drawn.animateTo(1f, tween(2600, delayMillis = 350, easing = FastOutSlowInEasing)) }
    val measurer = rememberTextMeasurer()
    val label = measurer.measure(
        stringResource(R.string.home_empty_peak),
        TextStyle(fontFamily = TextFont, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = scheme.onSurface), maxLines = 1, softWrap = false,
    )
    val ride = remember { PathParser().parsePathString(RIDE).toPath() }
    val hills = remember { PathParser().parsePathString(HILLS).toPath() }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // Landscape or split screen: only the words, and smaller.
        val low = maxHeight < 210.dp
        val head = if (low) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineLarge
        Column {
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = if (low) 8.dp else 20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.home_empty), style = head.copy(lineBreak = LineBreak.Heading), fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
                Text(stringResource(R.string.home_empty_text), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
            }
            if (!low) Canvas(Modifier.weight(1f).fillMaxWidth().padding(top = 28.dp)) {
                // Large text has taken the room.
                if (size.height < 90.dp.toPx()) return@Canvas
                // It goes on behind the round corners of the panel below.
                val below = 40.dp.toPx()
                val high = minOf(size.height + below, size.width * 0.86f)
                val top = size.height + below - high
                val place = Matrix().apply {
                    translate(0f, top)
                    scale(size.width / WIDE, high / HIGH)
                }
                fun placed(path: Path) = Path().apply {
                    addPath(path)
                    transform(place)
                }
                fun filled(path: Path) = Path().apply {
                    addPath(path)
                    lineTo(size.width, size.height + below)
                    lineTo(0f, size.height + below)
                    close()
                }
                val line = placed(ride)
                drawPath(filled(line), lerp(scheme.surface, ground, 0.16f))
                drawPath(filled(placed(hills)), lerp(scheme.surface, ground, 0.3f))
                drawPath(line, scheme.primary.copy(alpha = 0.55f), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f, 10.dp.toPx()))))
                val measure = PathMeasure().apply { setPath(line, false) }
                val done = Path()
                measure.getSegment(0f, measure.length * drawn.value, done, true)
                drawPath(done, scheme.primary, style = Stroke(5.dp.toPx(), cap = StrokeCap.Round))
                // The maximum counts once the line has passed it.
                val peak = place.map(PEAK)
                val passed = ((measure.getPosition(measure.length * drawn.value).x - peak.x) / 24.dp.toPx() + 1f).coerceIn(0f, 1f)
                drawCircle(scheme.onSurface, 11.dp.toPx() * passed, peak)
                drawCircle(scheme.tertiaryContainer, 7.5.dp.toPx() * passed, peak)
                val right = peak.x + 22.dp.toPx()
                val spot = if (right + label.size.width < size.width - 8.dp.toPx()) Offset(right, peak.y - label.size.height / 2)
                else Offset((size.width - label.size.width - 12.dp.toPx()).coerceAtLeast(0f), (peak.y - label.size.height - 16.dp.toPx()).coerceAtLeast(-24.dp.toPx()))
                drawText(label, topLeft = spot, alpha = passed)
            }
        }
    }
}
