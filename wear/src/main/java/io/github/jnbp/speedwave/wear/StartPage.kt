package io.github.jnbp.speedwave.wear

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.pager.VerticalPager
import androidx.wear.compose.foundation.pager.rememberPagerState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import io.github.jnbp.speedwave.core.Mode
import io.github.jnbp.speedwave.core.Settings
import io.github.jnbp.speedwave.core.SpeedFormat
import io.github.jnbp.speedwave.shared.Buzz
import io.github.jnbp.speedwave.shared.Sky
import io.github.jnbp.speedwave.shared.Store
import io.github.jnbp.speedwave.shared.TextFont
import io.github.jnbp.speedwave.shared.clockText
import io.github.jnbp.speedwave.shared.dayNowText
import io.github.jnbp.speedwave.shared.label
import io.github.jnbp.speedwave.shared.limitText
import io.github.jnbp.speedwave.shared.nearest
import io.github.jnbp.speedwave.shared.numberStyle
import io.github.jnbp.speedwave.shared.rememberWheel
import io.github.jnbp.speedwave.shared.roundWheel
import io.github.jnbp.speedwave.shared.wheelNumber
import io.github.jnbp.speedwave.shared.wheelUnit
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import io.github.jnbp.speedwave.shared.R as S

/**
 * The start page is a wheel itself: the crown turns how long, a tap on the mode changes what is
 * counted. At its end waits the whole day, with the arc of the sun. History and settings lie one
 * swipe further up.
 */
@Composable
fun StartPage(settings: Settings, onStart: (Int) -> Unit, onDayEnd: () -> Unit, onHistory: () -> Unit, onSettings: () -> Unit) {
    val history by Store.history.collectAsStateWithLifecycle()
    val pager = rememberPagerState { 2 }
    val scope = rememberCoroutineScope()
    val step = crownStep()
    var far by remember { mutableFloatStateOf(0f) }
    // The crown belongs to the wheel.
    OnCrown(pager.currentPage == 1) {
        far = (far + it).coerceIn(-step * 2, 0f)
        if (far <= -step) {
            far = 0f
            scope.launch { pager.animateScrollToPage(0) }
        }
    }
    VerticalPager(pager, rotaryScrollableBehavior = null) { page ->
        if (page == 0) StartWheel(settings, active = pager.currentPage == 0, onStart = onStart, onDayEnd = onDayEnd) else BoxWithConstraints(
            Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            val h = maxHeight
            val format = SpeedFormat(settings.unit)
            Column(Modifier.fillMaxWidth(0.76f), verticalArrangement = Arrangement.spacedBy(h * 0.03f), horizontalAlignment = Alignment.CenterHorizontally) {
                remember(history) { Store.recent(history) }?.let { (label, best) ->
                    Text("${stringResource(label)} ${format.fine(best.max)} ${format.unit.label}", fontSize = textSize(h * 0.068f), fontWeight = FontWeight.Medium, maxLines = 1)
                }
                val size = Modifier.fillMaxWidth().height(h * 0.25f)
                if (!history.isNullOrEmpty()) Button(
                    onClick = onHistory, modifier = size, colors = ButtonDefaults.filledTonalButtonColors(), icon = { Icon(painterResource(R.drawable.ic_history), null, Modifier.size(22.dp)) },
                ) { Text(stringResource(R.string.history), fontSize = textSize(h * 0.08f), maxLines = 1) }
                Button(
                    onClick = onSettings, modifier = size, colors = ButtonDefaults.filledTonalButtonColors(), icon = { Icon(painterResource(R.drawable.ic_settings), null, Modifier.size(22.dp)) },
                ) { Text(stringResource(S.string.settings), fontSize = textSize(h * 0.08f), maxLines = 1) }
            }
        }
    }
}

@Composable
private fun StartWheel(settings: Settings, active: Boolean, onStart: (Int) -> Unit, onDayEnd: () -> Unit) {
    val context = LocalContext.current
    val resources = context.resources
    val choices = Settings.LIMIT_CHOICES
    val wheel = rememberWheel(choices.size, nearest(choices, settings.limitMinutes))
    // Changed on the phone or in the settings.
    LaunchedEffect(settings.limitMinutes) { nearest(choices, settings.limitMinutes).let { if (it != wheel.index) wheel.go(it) } }
    var turns by remember { mutableIntStateOf(0) }
    LaunchedEffect(turns) {
        if (turns == 0) return@LaunchedEffect
        delay(160)
        wheel.settle()
        delay(400)
        // The same choice as on the phone's start page: kept, and shared with the phone.
        if (nearest(choices, settings.limitMinutes) != wheel.index) Store.change(Settings.LIMIT, choices[wheel.index].toString())
    }
    val step = crownStep()
    val index = wheel.index
    val at = wheel.position
    val day = (at - (choices.size - 2)).coerceIn(0f, 1f)
    val time by rememberSeconds(day > 0f)
    val colors = LocalSpeedColors.current
    val measurer = rememberTextMeasurer(cacheSize = 24)
    val labels = remember(resources) { choices.map { wheelNumber(resources, it) + if (it >= 60 && it != Settings.DAY) " h" else "" } }
    val spoken = limitText(resources, choices[index])
    OnCrown(active) {
        wheel.turn(it / step)
        turns++
    }
    BoxWithConstraints(
        Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val h = maxHeight
        val end = if (settings.dayEnd < 0) Sky.TO else settings.dayEnd
        Canvas(
            Modifier.fillMaxSize()
                .semantics {
                    contentDescription = spoken
                    progressBarRangeInfo = ProgressBarRangeInfo(index.toFloat(), 0f..(choices.size - 1f), choices.size - 2)
                    setProgress { wheel.go(it.roundToInt()); turns++; true }
                }
                // For watches whose crown does not turn: a tap to the side of the number.
                .pointerInput(Unit) {
                    detectTapGestures {
                        if (it.y < size.height * 0.62f) {
                            if (it.x < size.width * 0.3f) wheel.go(wheel.index - 1) else if (it.x > size.width * 0.7f) wheel.go(wheel.index + 1)
                            turns++
                        }
                    }
                },
        ) {
            if (day > 0f) with(Sky) { sky(end.toFloat(), time, center, size.minDimension / 2 * 0.88f, size.minDimension * 0.035f, alpha = day, shade = 0.28f, disc = true) }
            roundWheel(at, labels, colors, measurer, TextStyle(fontFamily = TextFont, fontWeight = FontWeight.SemiBold, fontSize = (h * 0.068f).toSp(), color = colors.ink), day)
        }
        val near = 1f - (abs(at - at.roundToInt()) * 2).coerceAtMost(1f)
        val here = at.roundToInt().coerceIn(0, choices.lastIndex)
        val minutes = choices[here]
        val whole = minutes == Settings.DAY
        Column(
            Modifier.padding(top = h * if (whole) 0.25f else 0.215f).graphicsLayer {
                translationX = (here - at) * size.height * 0.5f
                scaleX = 0.82f + 0.18f * near
                scaleY = scaleX
                alpha = 0.15f + 0.85f * near
            }.then(if (whole) Modifier.clickable(interactionSource = null, indication = null, onClick = onDayEnd) else Modifier),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                if (whole) stringResource(S.string.whole_day) else wheelNumber(resources, minutes), maxLines = 1, softWrap = false,
                style = if (whole) MaterialTheme.typography.titleLarge.copy(fontSize = textSize(h * 0.115f), lineHeight = textSize(h * 0.13f), fontWeight = FontWeight.Bold) else numberStyle(textSize(h * 0.215f)),
                color = Color.White,
            )
            Text(
                if (!whole) wheelUnit(resources, minutes) else dayNowText(context, settings.dayEnd),
                fontSize = textSize(h * 0.075f), color = Color.White, maxLines = 1,
            )
        }
        val tapped = remember { Animatable(0f) }
        val scope = rememberCoroutineScope()
        Box(
            Modifier.align(Alignment.TopCenter).padding(top = h * 0.575f).graphicsLayer {
                scaleX = 1f + tapped.value * 0.12f
                scaleY = scaleX
            }.clip(CircleShape).background(Color.White.copy(alpha = 0.16f)).clickable(role = Role.Button) {
                Store.change(Settings.MODE, Mode.entries[(settings.mode.ordinal + 1) % Mode.entries.size].id)
                Buzz.click()
                scope.launch {
                    tapped.snapTo(1f)
                    tapped.animateTo(0f, spring(dampingRatio = 0.4f, stiffness = 500f))
                }
            }.height(h * 0.16f).widthIn(min = h * 0.5f).padding(horizontal = h * 0.06f),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (settings.mode == Mode.Sprint) "${stringResource(settings.mode.label)} 0–${settings.sprintTarget}" else stringResource(settings.mode.label),
                fontSize = textSize(h * 0.075f), fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1,
            )
        }
        EdgeButton(
            onClick = { onStart(choices[wheel.index]) }, buttonSize = EdgeButtonSize.Small, modifier = Modifier.align(Alignment.BottomCenter),
            colors = ButtonDefaults.buttonColors(
                containerColor = lerp(MaterialTheme.colorScheme.primary, Color(0xFFFFE0B8), day), contentColor = lerp(MaterialTheme.colorScheme.onPrimary, Color(0xFF2B1452), day),
            ),
        ) { Text(stringResource(S.string.start), fontSize = textSize(h * 0.09f), fontWeight = FontWeight.SemiBold) }
    }
}

/** Turn the crown or pull the sun: until when a whole day goes. */
@Composable
fun DayEndPage(settings: Settings, onDone: () -> Unit) {
    val context = LocalContext.current
    var end by remember { mutableIntStateOf(if (settings.dayEnd < 0) -1 else Sky.step(settings.dayEnd.toFloat())) }
    var rest by remember { mutableFloatStateOf(0f) }
    val step = crownStep() * 0.7f
    val open = end < 0
    val shown by animateFloatAsState((if (open) Sky.TO else end).toFloat(), spring(dampingRatio = 0.8f, stiffness = 300f), label = "sun")
    val time by rememberSeconds()
    val said = if (open) stringResource(S.string.day_open) else clockText(context, end)
    OnCrown {
        rest += it
        val quarters = (rest / step).toInt()
        if (quarters != 0) {
            rest -= quarters * step
            // Beyond the latest time there is none.
            val next = (if (end < 0) Sky.TO + 15 else end) + quarters * 15
            end = if (next > Sky.TO) -1 else next.coerceAtLeast(Sky.FROM)
            Buzz.click()
        }
    }
    BoxWithConstraints(
        Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val h = maxHeight
        Canvas(
            Modifier.fillMaxSize().pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val next = Sky.minuteAt(change.position, Offset(size.width / 2f, size.height / 2f))
                    if (next != end) Buzz.click()
                    end = next
                }
            },
        ) { with(Sky) { sky(shown, time, center, size.minDimension / 2 * 0.88f, size.minDimension * 0.035f, shade = 0.28f, disc = true) } }
        Column(Modifier.padding(top = h * 0.25f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${stringResource(S.string.whole_day)}, ${stringResource(S.string.day_until_word)}", color = Color.White, fontSize = textSize(h * 0.068f), maxLines = 1)
            Text(said, color = Color.White, style = numberStyle(textSize(h * if (said.length > 5) 0.17f else 0.23f)), maxLines = 1, softWrap = false)
            Text(stringResource(S.string.day_or_battery, settings.dayBattery), color = Color.White, fontSize = textSize(h * 0.064f), maxLines = 1)
        }
        EdgeButton(
            onClick = {
                Store.change(Settings.DAY_END, end.toString())
                onDone()
            },
            buttonSize = EdgeButtonSize.Small, modifier = Modifier.align(Alignment.BottomCenter),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFE0B8), contentColor = Color(0xFF2B1452)),
        ) { Text(stringResource(S.string.set), fontSize = textSize(h * 0.066f), fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) }
    }
}
