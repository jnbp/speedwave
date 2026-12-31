package io.github.jnbp.speedwave.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import io.github.jnbp.speedwave.core.Settings
import io.github.jnbp.speedwave.core.dayEndMs
import io.github.jnbp.speedwave.shared.Battery
import io.github.jnbp.speedwave.shared.Buzz
import io.github.jnbp.speedwave.shared.Sky
import io.github.jnbp.speedwave.shared.Store
import io.github.jnbp.speedwave.shared.clockText
import io.github.jnbp.speedwave.shared.numberStyle
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import io.github.jnbp.speedwave.shared.R as S

/** Pull the sun to the time at which the day ends; the sky goes with it. Below, the charge at which it stops and saves. */
@Composable
fun DayScreen(settings: Settings, onStart: (() -> Unit)?, onBack: () -> Unit) {
    val context = LocalContext.current
    val ground = LocalGround.current
    // Under the finger first, kept when it lets go.
    var end by remember(settings.dayEnd) { mutableIntStateOf(settings.dayEnd) }
    var limit by remember(settings.dayBattery) { mutableIntStateOf(settings.dayBattery) }
    var last by remember { mutableIntStateOf(if (settings.dayEnd >= 0) settings.dayEnd else 17 * 60) }
    val open = end < 0
    val shown by animateFloatAsState((if (open) Sky.TO else end.coerceIn(Sky.FROM, Sky.TO)).toFloat(), spring(dampingRatio = 0.8f, stiffness = 300f), label = "sun")
    val time by produceState(0f) { while (true) withFrameMillis { value = it / 1000f } }
    val endText = if (open) stringResource(S.string.day_open) else clockText(context, end)
    val battery = remember { Battery.percent(context) }
    LightStatusBar()
    fun keep(minute: Int) {
        end = minute
        if (minute >= 0) last = minute
        Store.change(Settings.DAY_END, minute.toString())
    }
    Column(
        Modifier.fillMaxSize().drawBehind {
            // The page below the hill stays in the colour of the ground.
            drawRect(ground.color)
        },
    ) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val wide = constraints.maxWidth.toFloat()
            val tall = constraints.maxHeight.toFloat()
            val radius = minOf(wide * 0.38f, tall * 0.34f)
            val middle = Offset(wide / 2, tall * 0.56f)
            val label = stringResource(S.string.day_end)
            Canvas(
                Modifier.fillMaxSize()
                    .semantics {
                        contentDescription = label
                        stateDescription = endText
                        progressBarRangeInfo = ProgressBarRangeInfo(shown, Sky.FROM.toFloat()..Sky.TO.toFloat())
                        setProgress { keep(Sky.step(it)); true }
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            fun follow(spot: Offset) {
                                val minute = Sky.minuteAt(spot, middle)
                                if (minute != end) Buzz.click()
                                end = minute
                            }
                            follow(down.position)
                            down.consume()
                            drag(down.id) {
                                follow(it.position)
                                it.consume()
                            }
                            keep(end)
                        }
                    },
            ) {
                with(Sky) { sky(shown, time, middle, radius, 7.dp.toPx()) }
                fun hill(points: List<Float>, alpha: Float) = drawPath(
                    Path().apply {
                        moveTo(0f, size.height + 1f)
                        lineTo(0f, size.height * points.first())
                        points.zipWithNext().forEachIndexed { i, (a, b) ->
                            val step = size.width / (points.size - 1)
                            cubicTo(step * (i + 0.5f), size.height * a, step * (i + 0.5f), size.height * b, step * (i + 1), size.height * b)
                        }
                        lineTo(size.width, size.height + 1f)
                        close()
                    },
                    ground.color, alpha = alpha,
                )
                hill(listOf(0.86f, 0.8f, 0.9f, 0.78f, 0.88f, 0.82f), 0.45f)
                hill(listOf(0.95f, 0.9f, 0.97f, 0.88f, 0.95f, 0.9f), 1f)
            }
            Column(Modifier.align(Alignment.TopCenter).padding(top = with(LocalDensity.current) { (middle.y - radius * 0.52f).toDp() }), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (open) stringResource(S.string.day_no_end) else stringResource(S.string.day_until_word), color = Color.White, fontSize = 18.sp)
                Text(endText, color = Color.White, style = numberStyle(if (open) 58.sp else 68.sp), maxLines = 1)
                val hours = ((dayEndMs(System.currentTimeMillis(), end) - System.currentTimeMillis()) / 1_800_000f).roundToInt() / 2f
                val rest = if (open) stringResource(S.string.until_i_stop) else if (hours == 1f) stringResource(S.string.day_one_hour) else if (hours > 0f) stringResource(S.string.day_hours, String.format(Locale.getDefault(), if (hours % 1f == 0f) "%.0f" else "%.1f", hours)) else ""
                Text(rest, color = Color.White, fontSize = 17.sp)
            }
            Box(Modifier.statusBarsPadding()) { PageHead(stringResource(S.string.whole_day), Color.White, onBack) }
        }
        Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(onClick = { keep(if (open) last else -1) }, modifier = Modifier.align(Alignment.CenterHorizontally).height(48.dp)) {
                Text(stringResource(if (open) S.string.day_with_end else S.string.day_no_end), color = ground.on, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
            Text("${stringResource(S.string.day_battery)}: $limit %", color = ground.on, fontSize = 17.sp, fontWeight = FontWeight.Medium)
            BatteryBar(battery, limit, onChange = { limit = it }) { Store.change(Settings.DAY_BATTERY, limit.toString()) }
            Text(stringResource(S.string.day_text), color = ground.on, fontSize = 15.sp, lineHeight = 20.sp)
            if (onStart != null) BigButton(stringResource(S.string.day_start), Color(0xFFFFE0B8), Color(0xFF2B1452), onClick = onStart)
        }
    }
}

/** White signs in the status bar, for as long as the sky is behind it. */
@Composable
private fun LightStatusBar() {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        val before = bars.isAppearanceLightStatusBars
        bars.isAppearanceLightStatusBars = false
        onDispose { bars.isAppearanceLightStatusBars = before }
    }
}

/** The battery as it is, with a mark to pull to where it should stop. */
@Composable
private fun BatteryBar(now: Int, limit: Int, onChange: (Int) -> Unit, onDone: () -> Unit) {
    val ground = LocalGround.current
    val shown by animateFloatAsState(limit.toFloat(), label = "limit")
    val name = stringResource(S.string.day_battery)
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    Canvas(
        Modifier.fillMaxWidth().height(56.dp)
            .semantics {
                contentDescription = name
                stateDescription = "$limit %"
                progressBarRangeInfo = ProgressBarRangeInfo(limit.toFloat(), 5f..40f, 6)
                setProgress {
                    change((it / 5).roundToInt() * 5)
                    done()
                    true
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    var last = -1
                    fun follow(x: Float) {
                        val next = ((x / (size.width * 0.96f) * 100 / 5).roundToInt() * 5).coerceIn(5, 40)
                        if (next != last) Buzz.click()
                        last = next
                        change(next)
                    }
                    follow(down.position.x)
                    down.consume()
                    drag(down.id) {
                        follow(it.position.x)
                        it.consume()
                    }
                    done()
                }
            },
    ) {
        val line = 3.dp.toPx()
        val body = Size(size.width * 0.96f, size.height * 0.76f)
        val top = (size.height - body.height) / 2
        drawRoundRect(ground.on.copy(alpha = 0.85f), Offset(line / 2, top), Size(body.width - line, body.height), CornerRadius(14.dp.toPx()), style = Stroke(line))
        drawRoundRect(ground.on.copy(alpha = 0.85f), Offset(body.width + line, center.y - body.height * 0.2f), Size(size.width - body.width - line * 1.5f, body.height * 0.4f), CornerRadius(3.dp.toPx()))
        val inset = line * 2
        val room = body.width - 2 * inset
        fun fill(percent: Float, color: Color) = drawRoundRect(color, Offset(inset, top + inset), Size(room * percent / 100, body.height - 2 * inset), CornerRadius(9.dp.toPx()))
        fill(now.coerceIn(0, 100).toFloat(), ground.on.copy(alpha = 0.45f))
        fill(minOf(shown, now.toFloat()), Color(0xFFFFB59B))
        val x = inset + room * shown / 100
        drawLine(ground.on, Offset(x, 0f), Offset(x, size.height), 5.dp.toPx(), StrokeCap.Round)
        drawCircle(ground.on, 12.dp.toPx(), Offset(x, center.y))
    }
}
