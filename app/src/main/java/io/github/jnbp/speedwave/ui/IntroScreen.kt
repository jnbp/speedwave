package io.github.jnbp.speedwave.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jnbp.speedwave.R
import io.github.jnbp.speedwave.core.BuzzLevel
import io.github.jnbp.speedwave.core.BuzzPatterns
import io.github.jnbp.speedwave.core.CalmNumber
import io.github.jnbp.speedwave.core.Sentence
import io.github.jnbp.speedwave.core.Settings
import io.github.jnbp.speedwave.core.SpeedUnit
import io.github.jnbp.speedwave.core.VoiceLevel
import io.github.jnbp.speedwave.shared.Buzz
import io.github.jnbp.speedwave.shared.Dial
import io.github.jnbp.speedwave.shared.OtherDevice
import io.github.jnbp.speedwave.shared.Recorder
import io.github.jnbp.speedwave.shared.Store
import io.github.jnbp.speedwave.shared.TextFont
import io.github.jnbp.speedwave.shared.Voice
import io.github.jnbp.speedwave.shared.label
import io.github.jnbp.speedwave.shared.numberStyle
import io.github.jnbp.speedwave.shared.roundPlace
import io.github.jnbp.speedwave.shared.text
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.launch
import io.github.jnbp.speedwave.shared.R as S

private const val PAGES = 5
private const val PERMISSIONS = 1
private const val BUZZ = 2
private const val TALK = 3

/** The first start: five pages that show rather than explain, with one hill below that flows from page to page and becomes the start screen. */
@Composable
fun IntroScreen(settings: Settings, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState { PAGES }
    val scheme = MaterialTheme.colorScheme
    val ground = LocalGround.current
    val time by produceState(0f) {
        val begin = withFrameMillis { it }
        while (true) withFrameMillis { value = (it - begin) / 1000f }
    }
    // 0 to 1 at the end: the hill grows until it is the start screen.
    val rise = remember { Animatable(0f) }

    fun go(page: Int) {
        scope.launch { pager.animateScrollToPage(page, animationSpec = tween(520, easing = FastOutSlowInEasing)) }
    }
    fun finish() {
        // Seen to the end, the watch needs no card of its own on the start page.
        if (pager.currentPage == PAGES - 1 && OtherDevice.offer.value != OtherDevice.Offer.None) OtherDevice.decline(context)
        Voice.stop()
        scope.launch {
            rise.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
            onDone()
        }
    }
    // Whatever the answer is: the start button asks again when it has to.
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { go(PERMISSIONS + 1) }
    // The page before follows the finger.
    var pulling by remember { mutableStateOf(false) }
    PredictiveBackHandler(enabled = pulling || pager.currentPage > 0) { events ->
        val from = pager.currentPage
        pulling = true
        try {
            events.collect {
                val spot = from - it.progress * 0.8f
                pager.scrollToPage(spot.roundToInt(), spot - spot.roundToInt())
            }
            go((from - 1).coerceAtLeast(0))
        } catch (e: CancellationException) {
            go(from)
            throw e
        } finally {
            pulling = false
        }
    }
    LaunchedEffect(pager.settledPage, pulling) {
        if (pulling) return@LaunchedEffect
        // Felt once by itself, so it is clear what the page is about.
        if (pager.settledPage == BUZZ) Buzz.play(BuzzPatterns.of(Store.settings.value.buzzLevel, false)) else if (pager.settledPage != TALK) Voice.stop()
    }

    val at = (pager.currentPage + pager.currentPageOffsetFraction).coerceIn(0f, PAGES - 1f)
    val grounds = listOf(scheme.surface, scheme.primaryContainer, scheme.tertiaryContainer, scheme.secondaryContainer, scheme.surface)
    val inks = listOf(scheme.onSurface, scheme.onPrimaryContainer, scheme.onTertiaryContainer, scheme.onSecondaryContainer, scheme.onSurface)
    val back = blend(grounds, at)
    val ink = blend(inks, at)

    Box(Modifier.fillMaxSize().background(back)) {
        Canvas(Modifier.fillMaxSize()) { hills(at, time, rise.value, ground.color) }
        Column(Modifier.fillMaxSize()) {
            HorizontalPager(pager, Modifier.weight(1f).statusBarsPadding(), verticalAlignment = Alignment.Top) { page ->
                val away = pager.currentPage + pager.currentPageOffsetFraction - page
                BoxWithConstraints(
                    Modifier.fillMaxSize().graphicsLayer {
                        alpha = (1f - abs(away) * 1.4f).coerceIn(0f, 1f)
                        scaleX = 1f - abs(away).coerceAtMost(1f) * 0.08f
                        scaleY = scaleX
                    },
                ) {
                    val art = minOf(maxHeight * 0.52f, 320.dp)
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).padding(top = 14.dp, bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.fillMaxWidth().height(art), contentAlignment = Alignment.Center) {
                            when (page) {
                                0 -> SpeedArt(settings, time, art)
                                PERMISSIONS -> WayArt(time, settings.unit)
                                BUZZ -> BuzzArt(settings, time)
                                TALK -> TalkArt(time)
                                else -> PairArt(time)
                            }
                        }
                        Text(
                            stringResource(titles[page]), color = ink, fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, style = LocalTextStyle.current.copy(lineBreak = LineBreak.Heading),
                            modifier = Modifier.fillMaxWidth().padding(top = 14.dp).semantics { heading() },
                        )
                        Text(stringResource(texts[page]), color = ink, fontSize = 17.sp, lineHeight = 24.sp, textAlign = TextAlign.Center, style = LocalTextStyle.current.copy(lineBreak = LineBreak.Heading), modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
                        Spacer(Modifier.height(16.dp))
                        when (page) {
                            BUZZ -> Segments(BuzzLevel.entries, settings.buzzLevel, { stringResource(it.label) }, ink.copy(alpha = 0.12f), scheme.tertiary, scheme.onTertiary, ink) {
                                Store.change(Settings.BUZZ_LEVEL, it.id)
                                Buzz.play(BuzzPatterns.of(it, false))
                            }
                            TALK -> Segments(VoiceLevel.entries, settings.voice, { stringResource(it.label) }, ink.copy(alpha = 0.12f), scheme.secondary, scheme.onSecondary, ink) {
                                Store.change(Settings.VOICE, it.id)
                                if (it == VoiceLevel.Off) Voice.stop() else Voice.speak(sampleOf(it))
                            }
                            PAGES - 1 -> WatchItem()
                        }
                    }
                }
            }
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(top = 74.dp, bottom = 8.dp).alpha(1f - rise.value),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(Modifier.padding(bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    repeat(PAGES) { page ->
                        val near = (1f - abs(at - page)).coerceIn(0f, 1f)
                        Box(Modifier.size(width = 10.dp + 18.dp * near, height = 10.dp).background(lerp(ground.on.copy(alpha = 0.4f), ground.key, near), CircleShape))
                    }
                }
                val asks = pager.currentPage == PERMISSIONS && !Recorder.hasPermission(context)
                Button(
                    onClick = {
                        when {
                            asks -> permissions.launch(
                                listOfNotNull(
                                    Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION,
                                    Manifest.permission.POST_NOTIFICATIONS.takeIf { Build.VERSION.SDK_INT >= 33 },
                                ).toTypedArray(),
                            )
                            pager.currentPage < PAGES - 1 -> go(pager.currentPage + 1)
                            else -> finish()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(72.dp), shape = RoundedCornerShape(36.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ground.key, contentColor = ground.onKey),
                ) {
                    val label = if (asks) S.string.allow else if (pager.currentPage < PAGES - 1) S.string.next else S.string.lets_go
                    Text(stringResource(label), fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                }
                // Always there, so that the button above stays where it is.
                Box(Modifier.height(54.dp), contentAlignment = Alignment.Center) {
                    if (asks) TextButton(onClick = { go(PERMISSIONS + 1) }) { Text(stringResource(R.string.later), color = ground.on, fontSize = 17.sp) }
                    else if (pager.currentPage < PAGES - 1) TextButton(onClick = { finish() }) { Text(stringResource(R.string.skip), color = ground.on, fontSize = 17.sp) }
                }
            }
        }
    }
}

private val titles = listOf(S.string.intro_title, R.string.intro_permissions, R.string.intro_buzz, R.string.intro_voice, R.string.intro_pair)
private val texts = listOf(R.string.intro_text, R.string.intro_permissions_text, R.string.intro_buzz_text, R.string.intro_voice_text, R.string.intro_pair_text)

/** What a level sounds like, in one sentence. */
private fun sampleOf(level: VoiceLevel): Sentence {
    val speech = Voice.speech()
    return when (level) {
        VoiceLevel.High -> speech.speed(31 / 3.6f)
        VoiceLevel.Middle -> speech.distance(2_000.0)
        else -> speech.max(52 / 3.6f)
    }
}

private fun blend(all: List<Color>, at: Float): Color {
    val from = at.toInt().coerceIn(0, all.lastIndex)
    return lerp(all[from], all[(from + 1).coerceAtMost(all.lastIndex)], at - from)
}

/** Heights of the hill at even steps from left to right, one line for every page. */
private val shapes = listOf(
    floatArrayOf(0.44f, 0.72f, 0.62f, 0.75f, 0.58f, 0.83f),
    floatArrayOf(0.69f, 0.58f, 0.66f, 0.60f, 0.68f, 0.62f),
    floatArrayOf(0.56f, 0.63f, 0.59f, 0.62f, 0.64f, 0.58f),
    floatArrayOf(0.54f, 0.61f, 0.63f, 0.60f, 0.64f, 0.56f),
    floatArrayOf(0.77f, 0.66f, 0.62f, 0.72f, 0.63f, 0.84f),
)

private fun DrawScope.hills(at: Float, time: Float, rise: Float, color: Color) {
    val from = at.toInt().coerceIn(0, shapes.lastIndex)
    val to = (from + 1).coerceAtMost(shapes.lastIndex)
    // The hill stands on the panel with the buttons.
    val base = 268.dp.toPx()
    fun y(i: Int): Float {
        val share = shapes[from][i] + (shapes[to][i] - shapes[from][i]) * (at - from)
        val calm = size.height - base * share * 1.28f + sin(time * 1.1f + i * 1.3f) * 4.dp.toPx()
        return calm * (1f - rise) - rise * 40.dp.toPx()
    }
    val step = size.width / 5
    val path = Path().apply {
        moveTo(0f, size.height)
        lineTo(0f, y(0))
        for (i in 1..5) cubicTo(step * (i - 0.5f), y(i - 1), step * (i - 0.5f), y(i), step * i, y(i))
        lineTo(size.width, size.height)
        close()
    }
    drawPath(path, color)
}

/** Up once like a car when the key is turned, then a ride at a wavering pace. */
private fun rideSpeed(time: Float): Float = when {
    time < 1.2f -> 26f * (1f - cos(time / 1.2f * PI.toFloat()))
    time < 2.3f -> 52f - 23f * (1f - (1f - (time - 1.2f) / 1.1f).let { it * it * it })
    else -> 29f + 5f * sin((time - 2.3f) * 0.9f)
}

@Composable
private fun SpeedArt(settings: Settings, time: Float, size: Dp) {
    val speed = rideSpeed(time)
    val calm = remember { CalmNumber() }
    Dial(
        speed = speed, max = 52f, style = settings.dial, fill = settings.dialFill, colors = LocalSpeedColors.current,
        numberSize = 17.sp, thickness = size * 0.0085f, modifier = Modifier.size(size), animate = false, place = roundPlace(8.dp),
    )
    Column(Modifier.clearAndSetSemantics {}, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(calm.next(speed).toString(), style = numberStyle(92.sp))
        Text(settings.unit.label, fontSize = 18.sp, fontWeight = FontWeight.Medium)
    }
}

/** A way drawn on the map, the pin on it, and the speed that goes with it. */
@Composable
private fun WayArt(time: Float, unit: SpeedUnit) {
    val scheme = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer(cacheSize = 8)
    val calm = remember { CalmNumber() }
    val style = TextStyle(fontFamily = TextFont, fontWeight = FontWeight.Bold, fontSize = 19.sp, color = scheme.onPrimary)
    Canvas(Modifier.fillMaxHeight().fillMaxWidth()) {
        val scale = size.height / 282f
        val left = (size.width - 310f * scale) / 2
        fun p(x: Float, y: Float) = Offset(left + x * scale, (y * 0.78f + 62f) * scale)
        val way = Path().apply {
            p(30f, 236f).let { moveTo(it.x, it.y) }
            fun curve(a: Offset, b: Offset, c: Offset) = cubicTo(a.x, a.y, b.x, b.y, c.x, c.y)
            curve(p(80f, 214f), p(66f, 150f), p(118f, 152f))
            curve(p(170f, 154f), p(176f, 206f), p(214f, 172f))
            curve(p(252f, 138f), p(232f, 92f), p(280f, 62f))
        }
        val wide = 12f * scale
        drawPath(way, scheme.onPrimaryContainer.copy(alpha = 0.22f), style = Stroke(wide, cap = StrokeCap.Round))
        val measure = PathMeasure().apply { setPath(way, false) }
        val share = ((time % 4.2f) / 2.8f).coerceAtMost(1f).let { it * it * (3 - 2 * it) }
        val done = Path().also { measure.getSegment(0f, measure.length * share, it, true) }
        drawPath(done, scheme.primary, style = Stroke(wide, cap = StrokeCap.Round))
        val here = measure.getPosition((measure.length * share).coerceAtLeast(0.1f))
        val hop = abs(sin(time * 2.6f)) * 7f * scale
        val tip = Offset(here.x, here.y - hop)
        val head = 30f * scale
        val pin = Path().apply {
            moveTo(tip.x, tip.y)
            cubicTo(tip.x - head * 0.4f, tip.y - head * 0.7f, tip.x - head, tip.y - head * 1.1f, tip.x - head, tip.y - head * 1.7f)
            cubicTo(tip.x - head, tip.y - head * 3f, tip.x + head, tip.y - head * 3f, tip.x + head, tip.y - head * 1.7f)
            cubicTo(tip.x + head, tip.y - head * 1.1f, tip.x + head * 0.4f, tip.y - head * 0.7f, tip.x, tip.y)
            close()
        }
        drawPath(pin, scheme.tertiary)
        drawCircle(scheme.primaryContainer, head * 0.4f, Offset(tip.x, tip.y - head * 1.72f))
        val text = measurer.measure("${calm.next(29f + 5f * sin(time * 0.9f))} ${unit.label}", style)
        val spot = p(236f, 236f + 4f * sin(time * 1.7f))
        val room = Size(text.size.width + 38f * scale, 46f * scale)
        val corner = Offset(spot.x - room.width / 2, spot.y - room.height / 2)
        drawRoundRect(scheme.primary, corner, room, CornerRadius(room.height / 2))
        drawText(text, topLeft = Offset(spot.x - text.size.width / 2f, spot.y - text.size.height / 2f))
    }
}

/** The watch shakes in the very pattern that is felt. */
@Composable
private fun BuzzArt(settings: Settings, time: Float) {
    val scheme = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer(cacheSize = 4)
    val record = stringResource(S.string.new_record)
    val pattern = BuzzPatterns.of(settings.buzzLevel, false)
    Canvas(Modifier.fillMaxWidth().fillMaxHeight()) {
        val radius = size.minDimension * 0.3f
        val round = (time * 1000f) % (pattern.totalMs + 900f)
        val force = pattern.at(round)
        repeat(3) { i ->
            val share = (time / 2.1f + i / 3f) % 1f
            drawCircle(scheme.tertiary, radius * (1f + share * 0.75f), alpha = (1f - share) * 0.7f, style = Stroke((if (force > 0f) 5 else 3).dp.toPx()))
        }
        val away = force * sin(time * 80f) * (settings.buzzLevel.ordinal + 1.2f)
        val aside = away * 2.dp.toPx()
        withTransform({
            translate(aside, 0f)
            rotate(away * 1.2f)
        }) {
            val dark = Color(0xFF1B1420)
            drawRoundRect(dark, Offset(center.x - radius * 0.44f, center.y - radius * 1.62f), Size(radius * 0.88f, radius * 3.24f), CornerRadius(radius * 0.2f))
            drawCircle(dark, radius * 1.06f)
            drawCircle(Color.Black, radius * 0.94f)
            val number = measurer.measure("52", numberStyle((radius * 0.86f).toSp()).copy(color = Color(0xFFFFB59B)))
            drawText(number, topLeft = Offset(center.x - number.size.width / 2f, center.y - number.size.height * 0.62f))
            val line = measurer.measure(record, TextStyle(fontFamily = TextFont, fontWeight = FontWeight.Medium, fontSize = (radius * 0.18f).toSp(), color = Color.White))
            drawText(line, topLeft = Offset(center.x - line.size.width / 2f, center.y + radius * 0.4f))
        }
    }
}

/** A voice that goes up and down, and what it says. */
@Composable
private fun TalkArt(time: Float) {
    val scheme = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer(cacheSize = 2)
    val said = remember { Voice.speech().max(52 / 3.6f).text }
    Canvas(Modifier.fillMaxWidth().fillMaxHeight()) {
        val count = 15
        val slot = size.width * 0.8f / count
        repeat(count) { i ->
            val swell = 0.35f + 0.65f * sin(PI.toFloat() * (i + 0.5f) / count)
            val high = size.height * 0.62f * swell * (0.25f + 0.75f * abs(sin(time * (2.4f + i * 37 % 11 * 0.22f) + i)))
            drawRoundRect(
                scheme.secondary, Offset(size.width * 0.1f + i * slot + slot * 0.22f, size.height * 0.62f - high / 2), Size(slot * 0.56f, high), CornerRadius(slot * 0.28f),
            )
        }
        val text = measurer.measure(said, TextStyle(fontFamily = TextFont, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = scheme.onTertiaryContainer))
        val top = 8.dp.toPx() + 5.dp.toPx() * sin(time * 2.2f)
        val room = Size(text.size.width + 40.dp.toPx(), 48.dp.toPx())
        drawRoundRect(scheme.tertiaryContainer, Offset(center.x - room.width / 2, top), room, CornerRadius(room.height / 2))
        val tail = Path().apply {
            moveTo(center.x - 10.dp.toPx(), top + room.height - 1f)
            lineTo(center.x, top + room.height + 13.dp.toPx())
            lineTo(center.x + 10.dp.toPx(), top + room.height - 1f)
            close()
        }
        drawPath(tail, scheme.tertiaryContainer)
        drawText(text, topLeft = Offset(center.x - text.size.width / 2f, top + (room.height - text.size.height) / 2))
    }
}

/** Phone and watch with the same number at the same moment. */
@Composable
private fun PairArt(time: Float) {
    val ground = LocalGround.current
    val scheme = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer(cacheSize = 16)
    val calm = remember { CalmNumber() }
    Canvas(Modifier.fillMaxWidth().fillMaxHeight()) {
        val scale = size.height / 282f
        val left = (size.width - 310f * scale) / 2
        fun p(x: Float, y: Float) = Offset(left + x * scale, y * scale)
        val speed = 29f + 6f * sin(time * 1.1f)
        val text = calm.next(speed).toString()
        val frame = Color(0xFF15171F)
        drawRoundRect(frame, p(34f, 8f), Size(140f * scale, 262f * scale), CornerRadius(26f * scale))
        drawRoundRect(scheme.surfaceContainerHigh, p(41f, 15f), Size(126f * scale, 248f * scale), CornerRadius(20f * scale))
        val hill = Path().apply {
            val a = p(41f, 222f)
            moveTo(a.x, a.y)
            fun curve(x1: Float, y1: Float, x2: Float, y2: Float, x: Float, y: Float) = cubicTo(p(x1, y1).x, p(x1, y1).y, p(x2, y2).x, p(x2, y2).y, p(x, y).x, p(x, y).y)
            curve(70f, 190f, 84f, 214f, 108f, 196f)
            curve(132f, 178f, 150f, 190f, 167f, 172f)
            lineTo(p(167f, 243f).x, p(167f, 243f).y)
            curve(167f, 256f, 158f, 263f, 147f, 263f)
            lineTo(p(61f, 263f).x, p(61f, 263f).y)
            curve(48f, 263f, 41f, 254f, 41f, 243f)
            close()
        }
        drawPath(hill, ground.color)
        fun centred(what: String, style: TextStyle, spot: Offset) {
            val laid = measurer.measure(what, style)
            drawText(laid, topLeft = Offset(spot.x - laid.size.width / 2f, spot.y - laid.size.height / 2f))
        }
        centred(text, numberStyle((60f * scale).toSp()).copy(color = scheme.onSurface), p(104f, 112f))
        val middle = p(220f, 162f)
        val strap = Color(0xFF2B2A33)
        drawRoundRect(strap, Offset(middle.x - 28f * scale, middle.y - 90f * scale), Size(56f * scale, 180f * scale), CornerRadius(12f * scale))
        drawCircle(strap, 66f * scale, middle)
        drawCircle(Color.Black, 59f * scale, middle)
        for (i in 0..40) {
            val angle = Math.toRadians(-120.0 + 6 * i)
            fun edge(r: Float) = Offset(middle.x + r * scale * sin(angle).toFloat(), middle.y - r * scale * cos(angle).toFloat())
            drawLine(if (i < speed * 0.8f) Color(0xFFD8C2FF) else Color(0xFF4A4458), edge(55f), edge(48f), 2.4f * scale, StrokeCap.Round)
        }
        centred(text, numberStyle((44f * scale).toSp()).copy(color = Color.White), middle)
    }
}

/** The watch as it is right now: none, with Speedwave, or still without. */
@Composable
private fun WatchItem() {
    val context = LocalContext.current
    val offer by OtherDevice.offer.collectAsStateWithLifecycle()
    val name by OtherDevice.name.collectAsStateWithLifecycle()
    val title = name?.let { stringResource(R.string.intro_watch_connected, it) } ?: stringResource(R.string.intro_watch)
    val text = when {
        name == null -> R.string.intro_watch_none
        offer == OtherDevice.Offer.Missing -> R.string.intro_watch_missing
        offer == OtherDevice.Offer.Opened -> S.string.look_watch
        offer == OtherDevice.Offer.Failed -> S.string.offer_failed
        else -> R.string.intro_watch_there
    }
    Item(R.drawable.ic_watch, title, stringResource(text)) {
        if (offer == OtherDevice.Offer.Missing) {
            Button(onClick = { OtherDevice.open(context) }, modifier = Modifier.padding(top = 10.dp).height(48.dp)) { Text(stringResource(S.string.get_on_watch), fontSize = 16.sp) }
        }
    }
}

/** A card with a sign, a line and what it means. */
@Composable
fun Item(icon: Int, title: String, text: String, modifier: Modifier = Modifier, line: String? = null, more: @Composable () -> Unit = {}) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(26.dp), modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(18.dp)) {
            Icon(painterResource(icon), null, Modifier.padding(top = 1.dp).size(28.dp), tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.padding(start = 14.dp)) {
                Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                line?.let { Text(it, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 3.dp)) }
                Text(text, fontSize = 15.sp, lineHeight = 21.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 3.dp))
                more()
            }
        }
    }
}
