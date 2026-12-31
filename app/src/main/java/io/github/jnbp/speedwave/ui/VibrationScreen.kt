package io.github.jnbp.speedwave.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jnbp.speedwave.core.BuzzLevel
import io.github.jnbp.speedwave.core.BuzzPattern
import io.github.jnbp.speedwave.core.BuzzPatterns
import io.github.jnbp.speedwave.core.BuzzWhere
import io.github.jnbp.speedwave.core.Settings
import io.github.jnbp.speedwave.shared.Buzz
import io.github.jnbp.speedwave.shared.Store
import io.github.jnbp.speedwave.shared.label
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import io.github.jnbp.speedwave.shared.R as S

/** Whether the pattern buzzes at this moment: 1, else 0. */
fun BuzzPattern.at(ms: Float): Float {
    var end = 0L
    timings.forEachIndexed { i, length ->
        end += length
        if (ms < end) return if (i % 2 == 1) 1f else 0f
    }
    return 0f
}

/** Where a pattern being felt right now has got to, in ms; negative: none. */
@Composable
fun rememberBuzzing(hit: Int, pattern: BuzzPattern): State<Float> = produceState(-1f, hit) {
    if (hit == 0) return@produceState
    val begin = withFrameMillis { it }
    while (value <= pattern.totalMs) withFrameMillis { value = (it - begin).toFloat() }
    value = -1f
}

/** Phone and watch to tap: what is lit is felt. The slider sets the strength, and every change is felt at once. */
@Composable
fun VibrationScreen(settings: Settings, onBack: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val ground = scheme.tertiaryContainer
    val ink = scheme.onTertiaryContainer
    var hit by remember { mutableIntStateOf(0) }
    var level by remember { mutableStateOf(settings.buzzLevel) }
    LaunchedEffect(settings.buzzLevel) { level = settings.buzzLevel }
    val pattern = BuzzPatterns.of(level, false)
    val at by rememberBuzzing(hit, pattern)
    fun feel(of: BuzzLevel = level) {
        hit++
        Buzz.play(BuzzPatterns.of(of, false))
    }
    Column(Modifier.fillMaxSize().background(ground).statusBarsPadding()) {
        PageHead(stringResource(S.string.vibration), ink, onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val time by produceState(0f) { while (true) withFrameMillis { value = it / 1000f } }
            Row(Modifier.fillMaxWidth().height(250.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                val where = settings.buzzWhere
                listOf(BuzzWhere.Phone, BuzzWhere.Watch).forEach { device ->
                    val on = where == device || where == BuzzWhere.Both
                    val seen by animateFloatAsState(if (on) 1f else 0.35f, label = "device")
                    val name = stringResource(device.label)
                    Canvas(
                        Modifier.weight(1f).fillMaxHeight().alpha(seen).toggleable(on, interactionSource = null, indication = null, role = Role.Switch) {
                            // One of the two always stays.
                            val other = if (device == BuzzWhere.Phone) BuzzWhere.Watch else BuzzWhere.Phone
                            val next = if (on) other else if (where == other) BuzzWhere.Both else device
                            Store.change(Settings.BUZZ_WHERE, next.id)
                            feel()
                        }.semantics { contentDescription = name },
                    ) {
                        val force = if (on && at >= 0f) pattern.at(at) else 0f
                        if (on) repeat(3) { i ->
                            val share = (time / 2.3f + i / 3f) % 1f
                            drawCircle(scheme.tertiary, size.minDimension * (0.36f + share * 0.24f), alpha = (1f - share) * if (force > 0f) 0.8f else 0.28f, style = Stroke((if (force > 0f) 4 else 2).dp.toPx()))
                        }
                        val away = force * sin(time * 90f) * (level.ordinal + 1.4f) * 1.6.dp.toPx()
                        withTransform({
                            translate(away, 0f)
                            rotate(away * 0.25f)
                        }) { if (device == BuzzWhere.Phone) phone(scheme.primary, scheme.surface, ink) else watch(scheme.primary, ink) }
                    }
                }
            }
            Text(stringResource(S.string.buzz_where_now, stringResource(settings.buzzWhere.label)), color = ink, fontSize = 17.sp, fontWeight = FontWeight.Medium)
            // The pattern itself, running through while it is felt.
            val heights = remember(level) { List(BARS) { i -> pattern.at(i * SHOWN_MS / BARS + 20f) } }
            val bars = heights.mapIndexed { i, on -> animateFloatAsState(if (on > 0f) (0.5f + 0.5f * abs(sin(i * 1.9f))) * (0.45f + 0.275f * level.ordinal) else 0.05f, label = "bar") }
            Canvas(Modifier.fillMaxWidth().height(72.dp).clickable(interactionSource = null, indication = null) { feel() }) {
                val slot = size.width / BARS
                bars.forEachIndexed { i, bar ->
                    val past = at >= 0f && i * SHOWN_MS / BARS < at
                    val high = (bar.value * size.height).coerceAtLeast(slot * 0.5f)
                    drawRoundRect(
                        if (past) scheme.tertiary else ink.copy(alpha = if (bar.value > 0.1f) 0.85f else 0.3f),
                        Offset(i * slot + slot * 0.2f, (size.height - high) / 2), Size(slot * 0.6f, high), CornerRadius(slot * 0.3f),
                    )
                }
            }
            Text(stringResource(level.label), color = ink, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            val strength = stringResource(S.string.buzz_strength)
            Slider(
                value = level.ordinal.toFloat(), steps = 1, valueRange = 0f..2f, modifier = Modifier.semantics { contentDescription = strength },
                onValueChange = {
                    val next = BuzzLevel.entries[it.roundToInt()]
                    if (next != level) {
                        level = next
                        Store.change(Settings.BUZZ_LEVEL, next.id)
                        feel(next)
                    }
                },
                colors = SliderDefaults.colors(
                    thumbColor = scheme.tertiary, activeTrackColor = scheme.tertiary, inactiveTrackColor = ink.copy(alpha = 0.2f), activeTickColor = scheme.onTertiary, inactiveTickColor = ink,
                ),
            )
            CompositionLocalProvider(LocalContentColor provides ink) {
                val card = ink.copy(alpha = 0.1f)
                Toggle(S.string.buzz_best, null, settings.buzzMax, card) { Store.change(Settings.BUZZ_MAX, if (it) "1" else "0") }
                Toggle(S.string.buzz_record, S.string.buzz_record_text, settings.buzzRecord, card) {
                    Store.change(Settings.BUZZ_RECORD, if (it) "1" else "0")
                    if (it) Buzz.play(BuzzPatterns.of(level, true))
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        BigButton(stringResource(S.string.feel), scheme.tertiary, scheme.onTertiary, Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) { feel() }
    }
}

private const val BARS = 24
private const val SHOWN_MS = 2_000f

private fun DrawScope.phone(body: Color, screen: Color, ink: Color) {
    val high = size.height * 0.74f
    val wide = high * 0.5f
    val corner = Offset(center.x - wide / 2, center.y - high / 2)
    drawRoundRect(ink, corner, Size(wide, high), CornerRadius(wide * 0.17f))
    val rim = wide * 0.05f
    drawRoundRect(screen, corner + Offset(rim, rim), Size(wide - 2 * rim, high - 2 * rim), CornerRadius(wide * 0.13f))
    val hill = Path().apply {
        val floor = corner.y + high - rim * 2.4f
        val left = corner.x + rim * 2
        val right = corner.x + wide - rim * 2
        moveTo(left, floor)
        cubicTo(left + wide * 0.3f, floor, left + wide * 0.24f, floor - high * 0.34f, center.x, floor - high * 0.3f)
        cubicTo(center.x + wide * 0.2f, floor - high * 0.27f, center.x + wide * 0.16f, floor - high * 0.08f, right, floor)
        close()
    }
    drawPath(hill, body)
}

private fun DrawScope.watch(accent: Color, ink: Color) {
    val radius = size.height * 0.24f
    val strap = radius * 0.62f
    drawRoundRect(ink.copy(alpha = 0.7f), Offset(center.x - strap, center.y - radius * 1.7f), Size(strap * 2, radius * 3.4f), CornerRadius(radius * 0.3f))
    drawRoundRect(ink, Offset(center.x + radius * 0.98f, center.y - radius * 0.2f), Size(radius * 0.16f, radius * 0.4f), CornerRadius(radius * 0.06f))
    drawCircle(ink, radius)
    drawCircle(Color.Black, radius * 0.88f)
    drawArc(
        accent, 145f, 180f, false, Offset(center.x - radius * 0.7f, center.y - radius * 0.7f), Size(radius * 1.4f, radius * 1.4f),
        style = Stroke(radius * 0.13f, cap = StrokeCap.Round),
    )
}
