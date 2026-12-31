package io.github.jnbp.speedwave.wear

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import io.github.jnbp.speedwave.core.Curve
import io.github.jnbp.speedwave.core.Mode
import io.github.jnbp.speedwave.core.Settings
import io.github.jnbp.speedwave.core.SpeedFormat
import io.github.jnbp.speedwave.shared.DayChart
import io.github.jnbp.speedwave.shared.Result
import io.github.jnbp.speedwave.shared.Store
import io.github.jnbp.speedwave.shared.TestReport
import io.github.jnbp.speedwave.shared.accelerations
import io.github.jnbp.speedwave.shared.label
import io.github.jnbp.speedwave.shared.numberStyle
import io.github.jnbp.speedwave.shared.rememberGrowth
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import io.github.jnbp.speedwave.shared.R as S

@Composable
fun ResultPage(id: String, settings: Settings, onScrolled: (Boolean) -> Unit, onDone: () -> Unit) {
    val format = SpeedFormat(settings.unit)
    var result by remember(id) { mutableStateOf<Result?>(null) }
    LaunchedEffect(id) { result = Store.load(id) }
    val list = rememberScalingLazyListState(initialCenterItemIndex = 0)
    Scrolled(list, onScrolled)
    ScreenScaffold(
        scrollState = list,
        edgeButton = {
            EdgeButton(onClick = onDone, buttonSize = EdgeButtonSize.Small, colors = ButtonDefaults.filledTonalButtonColors()) { Text(stringResource(R.string.done)) }
        },
    ) { padding ->
        val shown = result ?: return@ScreenScaffold
        val summary = shown.summary
        val curves = remember(shown) { summary.runs.mapIndexed { i, run -> Curve.of(shown.engine.points, run, i + 1, 40) } }
        ScalingLazyColumn(state = list, autoCentering = null, contentPadding = padding, modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(format.fine(summary.max * rememberGrowth(shown)), style = numberStyle(50.sp), maxLines = 1)
                    Text("${format.unit.label} ${stringResource(S.string.max_short)}", fontSize = 14.sp)
                }
            }
            if (curves.isNotEmpty()) item {
                DayChart(curves, format.unit, LocalSpeedColors.current, MaterialTheme.colorScheme.tertiary, format::fine, 11.sp, Modifier.fillMaxWidth().height(80.dp))
            }
            when (shown.session.counting.mode) {
                Mode.Descents -> {
                    item { Line(stringResource(S.string.descents), summary.runs.size.toString()) }
                    item { Line(stringResource(S.string.down), format.height(summary.runDrop)) }
                }
                Mode.Laps -> {
                    item { Line(stringResource(S.string.laps), summary.laps.size.toString()) }
                    summary.bestLap?.let { item { Line(stringResource(S.string.best), SpeedFormat.lap(it.ms)) } }
                }
                Mode.Sprint -> {
                    item { Line(stringResource(S.string.attempts), summary.sprints.size.toString()) }
                    summary.bestSprint?.let { item { Line(stringResource(S.string.best_sprint_short), stringResource(S.string.seconds_short, SpeedFormat.lap(it.ms))) } }
                }
                Mode.All -> Unit
            }
            item { Line(stringResource(S.string.distance), format.distance(summary.distance)) }
            item { Line(stringResource(S.string.average_moving), format.fine(summary.averageMoving)) }
            item { Line(stringResource(S.string.average_total), format.fine(summary.averageTotal)) }
            item { Line(stringResource(S.string.duration), SpeedFormat.duration(summary.elapsedMs)) }
            if (summary.descent > 0f) item { Line(stringResource(S.string.descent), format.height(summary.descent)) }
            accelerations(shown.engine.points, settings.unit).forEach { (target, ms) ->
                item { Line("0–$target ${format.unit.label}", stringResource(S.string.seconds_short, String.format(Locale.getDefault(), "%.1f", ms / 1000f))) }
            }
            item { Line(stringResource(R.string.runs), summary.runs.size.toString()) }
        }
    }
}

@Composable
private fun Line(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** What was measured, newest first; a tap opens it. */
@Composable
fun HistoryPage(settings: Settings, onScrolled: (Boolean) -> Unit, onOpen: (String) -> Unit) {
    val history by Store.history.collectAsStateWithLifecycle()
    val format = SpeedFormat(settings.unit)
    val list = rememberScalingLazyListState(initialCenterItemIndex = 0)
    Scrolled(list, onScrolled)
    ScreenScaffold(scrollState = list) { padding ->
        ScalingLazyColumn(state = list, autoCentering = null, contentPadding = padding, modifier = Modifier.fillMaxSize()) {
            item { ListHeader { Text(stringResource(R.string.history)) } }
            items(history.orEmpty().take(50)) { entry ->
                val day = Instant.ofEpochMilli(entry.startMs).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
                Button(onClick = { onOpen(entry.id) }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.filledTonalButtonColors()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(day, fontSize = 14.sp, maxLines = 1)
                            Text(format.distance(entry.distance), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(format.fine(entry.max), style = numberStyle(20.sp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun Scrolled(list: ScalingLazyListState, onScrolled: (Boolean) -> Unit) {
    LaunchedEffect(list) { snapshotFlow { list.canScrollBackward }.collect { onScrolled(it) } }
}

@Composable
fun SelfTestPage(report: TestReport, onClose: (kept: Boolean) -> Unit) {
    val list = rememberScalingLazyListState(initialCenterItemIndex = 0)
    val bad = report.checks.count { it.ok == false }
    ScreenScaffold(scrollState = list) { padding ->
        ScalingLazyColumn(state = list, autoCentering = null, contentPadding = padding, modifier = Modifier.fillMaxSize()) {
            item {
                ListHeader {
                    Text(
                        if (bad == 0) stringResource(S.string.test_all_ok) else stringResource(S.string.test_some_bad, bad, report.checks.size),
                        textAlign = TextAlign.Center,
                    )
                }
            }
            items(report.checks) { check ->
                val color = if (check.ok == false) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(when (check.ok) { true -> "✓"; false -> "✗"; null -> "–" }, color = color, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Column {
                        Text(stringResource(check.title), fontSize = 14.sp)
                        if (check.detail.isNotEmpty()) Text(check.detail, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item { Button(onClick = { onClose(true) }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.filledTonalButtonColors()) { Text(stringResource(S.string.test_look)) } }
            item { Button(onClick = { onClose(false) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(S.string.test_done)) } }
        }
    }
}
