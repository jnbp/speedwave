package io.github.jnbp.speedwave.wear

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import io.github.jnbp.speedwave.core.BuzzLevel
import io.github.jnbp.speedwave.core.BuzzPatterns
import io.github.jnbp.speedwave.core.Settings
import io.github.jnbp.speedwave.core.VoiceLevel
import io.github.jnbp.speedwave.shared.Buzz
import io.github.jnbp.speedwave.shared.Store
import io.github.jnbp.speedwave.shared.Voice
import io.github.jnbp.speedwave.shared.label
import io.github.jnbp.speedwave.shared.text
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import io.github.jnbp.speedwave.shared.R as S

/** A few steps on the crown inside a ring of ticks that fills with them; [lively]: 0 to 1, how much the ring trembles right now. */
@Composable
private fun <T> LevelPage(
    title: String, all: List<T>, chosen: T, label: @Composable (T) -> String, note: @Composable (T) -> String, share: (T) -> Float, button: Int,
    color: Color, onColor: Color, lively: () -> Float, onPick: (T) -> Unit, onButton: () -> Unit,
) {
    var rest by remember { mutableFloatStateOf(0f) }
    val step = crownStep()
    val filled by animateFloatAsState(share(chosen), spring(dampingRatio = 0.6f, stiffness = 260f), label = "level")
    val time by rememberSeconds()
    val now by rememberUpdatedState(chosen)
    OnCrown {
        rest = (rest + it).coerceIn(-step * 1.5f, step * 1.5f)
        if (abs(rest) >= step) {
            val next = all.getOrNull(all.indexOf(now) + if (rest > 0) 1 else -1)
            rest = 0f
            if (next != null) onPick(next)
        }
    }
    BoxWithConstraints(
        Modifier.fillMaxSize().clickable(interactionSource = null, indication = null) {
            // Without a crown that turns: a tap goes on to the next.
            onPick(all[(all.indexOf(now) + 1) % all.size])
        },
        contentAlignment = Alignment.TopCenter,
    ) {
        val h = maxHeight
        val dim = LocalSpeedColors.current.dim
        val force = lively()
        Canvas(Modifier.fillMaxSize()) {
            val unit = size.minDimension / 200
            for (i in 0..60) {
                val angle = Math.toRadians(-126.0 + 252.0 * i / 60)
                val lit = i / 60f <= filled && filled > 0.01f
                val wave = if (force > 0f) force * 9f * abs(sin(time * 60f + i)) else sin(time * 2f + i / 5f) * 1.4f
                val inner = 84f - if (lit) wave.coerceAtLeast(0f) + 3f * filled else 0f
                fun at(r: Float) = Offset(center.x + r * unit * sin(angle).toFloat(), center.y - r * unit * cos(angle).toFloat())
                drawLine(if (lit) color else dim.copy(alpha = dim.alpha * 0.6f), at(96f), at(inner), 3f * unit, StrokeCap.Round)
            }
        }
        Column(
            Modifier.padding(top = h * 0.22f).fillMaxWidth(0.7f).graphicsLayer { translationX = force * sin(time * 90f) * 3.dp.toPx() },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, fontSize = textSize(h * 0.066f), color = color, maxLines = 1)
            val name = label(chosen)
            Text(
                name, fontSize = textSize(h * if (name.length > 10) 0.115f else 0.165f), lineHeight = textSize(h * if (name.length > 10) 0.125f else 0.18f), fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.padding(top = h * 0.02f),
            )
            Text(note(chosen), fontSize = textSize(h * 0.06f), lineHeight = textSize(h * 0.072f), textAlign = TextAlign.Center, maxLines = 3, modifier = Modifier.padding(top = h * 0.015f))
        }
        EdgeButton(
            onClick = onButton, buttonSize = EdgeButtonSize.Small, modifier = Modifier.align(Alignment.BottomCenter),
            colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = onColor),
        ) { Text(stringResource(button), fontSize = textSize(h * 0.08f), fontWeight = FontWeight.SemiBold) }
    }
}

/** How strongly a maximum is felt; every step can be felt at once. */
@Composable
fun StrengthPage(settings: Settings) {
    var level by remember { mutableStateOf(settings.buzzLevel) }
    var hit by remember { mutableIntStateOf(0) }
    val force by produceState(0f, hit) {
        if (hit == 0) return@produceState
        val begin = withFrameMillis { it }
        val timings = BuzzPatterns.of(level, false).timings
        val total = timings.sum()
        var past = 0f
        while (past <= total) {
            withFrameMillis { past = (it - begin).toFloat() }
            var end = 0L
            value = if (timings.indexOfFirst { length -> end += length; past < end } % 2 == 1) 1f else 0f
        }
        value = 0f
    }
    fun feel(of: BuzzLevel) {
        hit++
        Buzz.play(BuzzPatterns.of(of, false))
    }
    val hint = stringResource(S.string.turn_to_unlock)
    LevelPage(
        stringResource(S.string.new_max), BuzzLevel.entries, level, { stringResource(it.label) }, { hint }, { (it.ordinal + 1) / 3f }, S.string.feel,
        MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.onTertiary, { force },
        onPick = {
            level = it
            Store.change(Settings.BUZZ_LEVEL, it.id)
            feel(it)
        },
    ) { feel(level) }
}

/** How much the voice says, and a sentence of it to listen to. */
@Composable
fun VoiceLevelPage(settings: Settings) {
    var level by remember { mutableStateOf(settings.voice) }
    DisposableEffect(Unit) { onDispose { Voice.stop() } }
    LevelPage(
        stringResource(S.string.voice), VoiceLevel.entries, level, { stringResource(it.label) }, { stringResource(it.text) }, { it.ordinal / 3f }, S.string.listen,
        MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary, { 0f },
        onPick = {
            level = it
            Store.change(Settings.VOICE, it.id)
            Buzz.click()
        },
    ) {
        val speech = Voice.speech()
        Voice.speak(
            when (level) {
                VoiceLevel.High -> speech.speed(31 / 3.6f)
                VoiceLevel.Middle -> speech.distance(2_000.0)
                VoiceLevel.Low -> speech.max(52 / 3.6f)
                VoiceLevel.Off -> speech.ready
            },
        )
    }
}
