package io.github.jnbp.speedwave.wear

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import io.github.jnbp.speedwave.core.LiveState
import io.github.jnbp.speedwave.core.Mode
import io.github.jnbp.speedwave.core.Settings
import io.github.jnbp.speedwave.core.SpeedFormat
import io.github.jnbp.speedwave.core.Tally
import io.github.jnbp.speedwave.shared.LapPicture
import io.github.jnbp.speedwave.shared.LegsPicture
import io.github.jnbp.speedwave.shared.RunChart
import io.github.jnbp.speedwave.shared.SprintPicture
import io.github.jnbp.speedwave.shared.calmSpeed
import io.github.jnbp.speedwave.shared.deltaText
import io.github.jnbp.speedwave.shared.label
import io.github.jnbp.speedwave.shared.numberStyle
import io.github.jnbp.speedwave.shared.partText
import io.github.jnbp.speedwave.shared.targetText
import kotlinx.coroutines.delay
import io.github.jnbp.speedwave.shared.R as S

/** What the mode is about, big, and a small picture of it. */
@Composable
fun ModePage(state: LiveState, settings: Settings, format: SpeedFormat, h: Dp) {
    val resources = LocalContext.current.resources
    val tally = state.tally
    val mode = state.counting.mode
    val speed by calmSpeed(state.speed, format, settings.decimal)
    val running = mode == Mode.Laps && tally.lapStartMs > 0 || mode == Mode.Sprint && tally.sprintStartMs > 0
    val now by produceState(System.currentTimeMillis(), running) {
        while (running) {
            value = System.currentTimeMillis()
            delay(100)
        }
    }
    val number = when {
        mode == Mode.Laps && tally.lapStartMs > 0 -> SpeedFormat.lap(now - tally.lapStartMs)
        mode == Mode.Sprint -> SpeedFormat.lap(if (tally.sprintStartMs > 0) now - tally.sprintStartMs else tally.lastSprintMs)
        else -> speed
    }
    val top = "${stringResource(S.string.max_short)} ${format.fine(state.max)}"
    val line = when {
        mode == Mode.Laps && tally.deltaMs != Tally.UNKNOWN -> deltaText(resources, tally.deltaMs)
        mode == Mode.Laps && tally.bestLapMs > 0 -> stringResource(S.string.best_short, SpeedFormat.lap(tally.bestLapMs))
        mode == Mode.Sprint -> "0–${targetText(state, format)}"
        mode == Mode.Descents && tally.drop > 0f -> "$top · ${format.height(tally.drop)}"
        else -> "$top ${format.unit.label}"
    }
    val colors = LocalSpeedColors.current
    Column(Modifier.fillMaxSize().padding(top = h * 0.13f), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(partText(resources, state), fontSize = textSize(h * 0.07f), lineHeight = textSize(h * 0.08f), fontWeight = FontWeight.Medium, color = colors.accent, maxLines = 1)
        Text(
            number, style = numberStyle(textSize(h * if (number.length > 4) 0.17f else 0.215f)), maxLines = 1, softWrap = false,
            color = Color.White.copy(alpha = if (state.hasFix) 1f else 0.35f),
        )
        Text(
            line, fontSize = textSize(h * 0.066f), lineHeight = textSize(h * 0.08f), fontWeight = FontWeight.SemiBold, maxLines = 1,
            color = if (mode == Mode.Laps && tally.deltaMs != Tally.UNKNOWN) { if (tally.deltaMs <= 0) colors.accent else colors.mark } else Color.White,
        )
        Box(Modifier.padding(top = h * 0.015f).fillMaxWidth(0.62f).height(h * 0.21f), contentAlignment = Alignment.Center) {
            when {
                mode == Mode.Descents && tally.legs.isNotEmpty() -> LegsPicture(tally.legs.takeLast(4), colors, format::fine, 0.1.sp, 4.dp, Modifier.fillMaxSize())
                mode == Mode.Laps && tally.laps > 0 -> LapPicture(state.trail, tally.lapInTrail, colors, 5.dp, Modifier.fillMaxSize())
                mode == Mode.Sprint && (tally.lastSprint != null || tally.bestSprint != null) -> SprintPicture(tally, state.counting.target, "", colors, 8.sp, 3.dp, Modifier.fillMaxSize())
                mode == Mode.Laps -> Hint(S.string.lap_hint_short, h)
                mode == Mode.Sprint -> Hint(S.string.sprint_hint, h)
                else -> RunChart(state.current, state.best, format.unit, colors, Modifier.fillMaxSize(), dot = 4.dp, headroom = 4.dp)
            }
        }
    }
}

@Composable
private fun Hint(text: Int, h: Dp) = Text(stringResource(text), fontSize = textSize(h * 0.06f), lineHeight = textSize(h * 0.074f), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
