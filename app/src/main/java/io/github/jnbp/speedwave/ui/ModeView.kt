package io.github.jnbp.speedwave.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import io.github.jnbp.speedwave.shared.targetText
import kotlinx.coroutines.delay
import io.github.jnbp.speedwave.shared.R as S

/** The time of the moment, ten times a second, for clocks that run on the screen. */
@Composable
fun rememberTenths(running: Boolean): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(running) {
        while (running) {
            now = System.currentTimeMillis()
            delay(100)
        }
    }
    return now
}

/** What the mode is about, big, with a picture of it: the mountain, the track, or the attempt. */
@Composable
fun ModeView(state: LiveState, settings: Settings, format: SpeedFormat) {
    val resources = LocalContext.current.resources
    val tally = state.tally
    val colors = LocalSpeedColors.current
    val speed by calmSpeed(state.speed, format, settings.decimal)
    val mode = state.counting.mode
    val running = mode == Mode.Laps && tally.lapStartMs > 0 || mode == Mode.Sprint && tally.sprintStartMs > 0
    val now = rememberTenths(running)
    val number: String
    val caption: String
    when (mode) {
        Mode.Laps -> {
            number = if (tally.lapStartMs > 0) SpeedFormat.lap(now - tally.lapStartMs) else speed
            caption = if (tally.lapStartMs > 0) stringResource(S.string.lap_number, tally.laps + 1) else format.unit.label
        }
        Mode.Sprint -> {
            val ms = if (tally.sprintStartMs > 0) now - tally.sprintStartMs else tally.lastSprintMs
            number = SpeedFormat.lap(ms)
            caption = stringResource(S.string.sprint_seconds, targetText(state, format))
        }
        else -> {
            number = speed
            caption = format.unit.label
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().padding(top = 50.dp)) {
        val size = with(LocalDensity.current) { (minOf(maxWidth, maxHeight * 0.8f) * if (number.length > 4) 0.28f else if (number.length > 3) 0.34f else 0.42f).toSp() }
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                number, style = numberStyle(size), maxLines = 1, softWrap = false,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (state.hasFix) 1f else 0.3f),
            )
            Text(caption, fontSize = 20.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
            if (mode == Mode.Laps && tally.lapStartMs > 0 || mode == Mode.Sprint) {
                Text("$speed ${format.unit.label}", fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            }
            if (mode == Mode.Laps && tally.deltaMs != Tally.UNKNOWN) {
                val ahead = tally.deltaMs <= 0
                Text(
                    "${deltaText(resources, tally.deltaMs)} ${stringResource(S.string.to_best_lap)}", fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                    color = if (ahead) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(top = 10.dp).background(if (ahead) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer, RoundedCornerShape(18.dp))
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), contentAlignment = Alignment.Center) {
                when {
                    mode == Mode.Descents && tally.legs.isNotEmpty() -> LegsPicture(tally.legs, colors, format::fine, 15.sp, 7.dp, Modifier.fillMaxSize())
                    mode == Mode.Laps && tally.laps > 0 -> LapPicture(state.trail, tally.lapInTrail, colors, 11.dp, Modifier.fillMaxSize())
                    mode == Mode.Laps -> Hint(S.string.lap_hint)
                    mode == Mode.Sprint && (tally.lastSprint != null || tally.bestSprint != null) ->
                        SprintPicture(tally, state.counting.target, targetText(state, format), colors, 15.sp, 6.dp, Modifier.fillMaxSize())
                    mode == Mode.Sprint -> Hint(S.string.sprint_hint)
                    else -> RunChart(state.current, state.best, format.unit, colors.copy(mark = LocalGround.current.key), Modifier.fillMaxSize(), headroom = 10.dp)
                }
            }
        }
    }
}

@Composable
private fun Hint(text: Int) = Text(stringResource(text), fontSize = 19.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 24.dp))
