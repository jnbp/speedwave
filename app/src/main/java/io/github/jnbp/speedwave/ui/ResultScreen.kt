package io.github.jnbp.speedwave.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import io.github.jnbp.speedwave.R
import io.github.jnbp.speedwave.core.Curve
import io.github.jnbp.speedwave.core.Mode
import io.github.jnbp.speedwave.core.SegmentKind
import io.github.jnbp.speedwave.core.Settings
import io.github.jnbp.speedwave.core.Source
import io.github.jnbp.speedwave.core.SpeedFormat
import io.github.jnbp.speedwave.core.Summary
import io.github.jnbp.speedwave.core.gpxOf
import io.github.jnbp.speedwave.shared.DayChart
import io.github.jnbp.speedwave.shared.DayStrip
import io.github.jnbp.speedwave.shared.MiniChart
import io.github.jnbp.speedwave.shared.Result
import io.github.jnbp.speedwave.shared.Store
import io.github.jnbp.speedwave.shared.accelerations
import io.github.jnbp.speedwave.shared.label
import io.github.jnbp.speedwave.shared.numberStyle
import io.github.jnbp.speedwave.shared.rememberGrowth
import io.github.jnbp.speedwave.shared.text
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.jnbp.speedwave.shared.R as S

@Composable
fun ResultScreen(id: String, settings: Settings, onDone: () -> Unit) {
    var loaded by remember(id) { mutableStateOf(false) }
    var result by remember(id) { mutableStateOf<Result?>(null) }
    LaunchedEffect(id) {
        result = Store.load(id)
        loaded = true
    }
    val shown = result
    if (shown != null) ResultPage(shown, settings, onDone)
    else if (loaded) Column(Modifier.fillMaxSize().statusBarsPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.not_found), style = MaterialTheme.typography.titleLarge)
        Button(onClick = onDone) { Text(stringResource(R.string.back)) }
    }
}

@Composable
private fun ResultPage(result: Result, settings: Settings, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val format = SpeedFormat(settings.unit)
    val summary = result.summary
    val resources = context.resources
    val ground = LocalGround.current
    val colors = LocalSpeedColors.current
    var onMap by rememberSaveable { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    val day = Instant.ofEpochMilli(summary.startMs).atZone(ZoneId.systemDefault())
    val date = day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL))
    val curves = remember(result) { summary.runs.mapIndexed { i, run -> Curve.of(result.engine.points, run, i + 1, 60) } }
    val fastest = summary.runs.indexOf(summary.fastest)
    val mode = summary.mode(result)
    val runs = mode == Mode.Descents || result.session.profile.lifts

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).statusBarsPadding()) {
        Row(Modifier.padding(start = 8.dp, end = 16.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDone, modifier = Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back)) }
            Text(date, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            TextButton(onClick = { onMap = !onMap }) {
                Text(stringResource(if (onMap) S.string.view_curve else S.string.view_map), fontSize = 16.sp)
            }
        }
        LazyColumn(Modifier.weight(1f).background(ground.color)) {
            item {
                Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
                    Row(Modifier.padding(start = 24.dp), verticalAlignment = Alignment.Bottom) {
                        Text(format.fine(summary.max * rememberGrowth(result)), style = numberStyle(96.sp), maxLines = 1)
                        Text(
                            "${format.unit.label} ${stringResource(S.string.max_short)}", fontSize = 18.sp, fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(start = 10.dp, bottom = 16.dp),
                        )
                    }
                    if (onMap) {
                        val points = result.engine.points
                        val step = (points.size / 4_000).coerceAtLeast(1)
                        val (trail, shares) = remember(result) {
                            val kept = points.filterIndexed { i, _ -> i % step == 0 }
                            DoubleArray(kept.size * 2) { if (it % 2 == 0) kept[it / 2].lat else kept[it / 2].lon } to
                                FloatArray(kept.size) { (kept[it].speed / summary.max.coerceAtLeast(0.1f)).coerceIn(0f, 1f) }
                        }
                        TrackMap(trail, shares, Modifier.fillMaxWidth().height(360.dp))
                    } else {
                        DayChart(curves, format.unit, colors, ground.key, format::fine, 14.sp, Modifier.fillMaxWidth().height(250.dp))
                    }
                }
            }
            if (result.session.counting.day) item { DayCard(result) }
            item {
                Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (mode != Mode.All) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        when (mode) {
                            Mode.Laps -> {
                                Value(stringResource(S.string.laps), summary.laps.size.toString())
                                summary.bestLap?.let { Value(stringResource(S.string.best), SpeedFormat.lap(it.ms)) }
                                if (summary.laps.isNotEmpty()) Value(stringResource(S.string.average), SpeedFormat.lap(summary.laps.sumOf { it.ms } / summary.laps.size))
                            }
                            Mode.Sprint -> {
                                Value(stringResource(S.string.attempts), summary.sprints.size.toString())
                                summary.bestSprint?.let { Value(stringResource(S.string.best_sprint_short), stringResource(S.string.seconds_short, SpeedFormat.lap(it.ms))) }
                                Value(stringResource(S.string.sprint_target), "${format.value(result.session.counting.target).roundToInt()} ${format.unit.label}")
                            }
                            else -> {
                                Value(stringResource(S.string.descents), summary.runs.size.toString())
                                Value(stringResource(S.string.down), format.height(summary.runDrop))
                                summary.runs.maxOfOrNull { it.drop }?.let { Value(stringResource(R.string.longest_descent), format.height(it)) }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Value(stringResource(S.string.distance), format.distance(summary.distance))
                        Value(stringResource(S.string.average_moving), format.fine(summary.averageMoving))
                        Value(stringResource(S.string.average_total), format.fine(summary.averageTotal))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Value(stringResource(S.string.duration), SpeedFormat.duration(summary.elapsedMs))
                        if (result.session.profile.pushes) {
                            summary.fastest?.let { Value(stringResource(R.string.best_sprint), stringResource(R.string.seconds, String.format(Locale.getDefault(), "%.0f", it.sprintMs / 1000f))) }
                            Value(stringResource(R.string.best_push), "+" + format.fine(summary.bestPush))
                        } else {
                            Value(stringResource(S.string.descent), format.height(summary.descent))
                            Value(
                                stringResource(R.string.measured_with),
                                stringResource(
                                    when (result.session.source) {
                                        Source.Phone -> R.string.by_phone
                                        Source.Watch -> R.string.by_watch
                                        Source.Both -> R.string.by_both
                                    },
                                ),
                            )
                        }
                    }
                    val sprints = remember(result, settings.unit) { accelerations(result.engine.points, settings.unit) }
                    if (sprints.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(36.dp)) {
                        sprints.forEach { (target, ms) ->
                            Value("0–$target ${format.unit.label}", stringResource(R.string.seconds, String.format(Locale.getDefault(), "%.1f", ms / 1000f)))
                        }
                    }
                }
            }
            if (mode == Mode.Laps) itemsIndexed(summary.laps) { i, lap ->
                Line(resources.getString(S.string.lap_number, lap.number), format.fine(lap.max), SpeedFormat.lap(lap.ms), best = lap === summary.bestLap, last = i == summary.laps.lastIndex)
            } else if (mode == Mode.Sprint) itemsIndexed(summary.sprints) { i, sprint ->
                Line(
                    resources.getString(S.string.attempt_number, sprint.number), "", resources.getString(S.string.seconds_short, SpeedFormat.lap(sprint.ms)),
                    best = sprint === summary.bestSprint, last = i == summary.sprints.lastIndex,
                )
            } else itemsIndexed(summary.runs) { i, run ->
                Column(Modifier.padding(horizontal = 24.dp)) {
                    HorizontalDivider(color = ground.line)
                    Row(Modifier.fillMaxWidth().height(60.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(stringResource(if (mode == Mode.Descents) S.string.descent_number else S.string.run, i + 1), color = ground.on, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.width(if (mode == Mode.Descents) 96.dp else 76.dp))
                        MiniChart(curves[i].speeds.asList(), if (i == fastest) ground.key else ground.on.copy(alpha = 0.45f), Modifier.weight(1f).height(38.dp), top = summary.max)
                        Text(
                            if (runs) format.height(run.drop) else format.distance(run.distance),
                            color = ground.on, fontSize = 15.sp,
                        )
                        Text(format.fine(run.max), color = ground.on, style = numberStyle(21.sp))
                    }
                }
            }
            item {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { scope.launch { sharePicture(context, result, curves, format, ground, day) } },
                            modifier = Modifier.weight(1f).height(62.dp), shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ground.chip, contentColor = ground.onChip),
                        ) { Text(stringResource(R.string.share_picture), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
                        Button(
                            onClick = onDone,
                            modifier = Modifier.weight(1f).height(62.dp), shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ground.key, contentColor = ground.onKey),
                        ) { Text(stringResource(R.string.done), fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        TextButton(onClick = { scope.launch { share(context, result, date) } }) { Text(stringResource(R.string.export_gpx), color = ground.on, fontSize = 16.sp) }
                        TextButton(onClick = { asking = true }) { Text(stringResource(R.string.delete), color = ground.on, fontSize = 16.sp) }
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
        }
    }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.delete_title)) },
            text = { Text(stringResource(R.string.delete_text)) },
            confirmButton = {
                TextButton(onClick = {
                    asking = false
                    Store.delete(result.session.id)
                    onDone()
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { asking = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

private fun Summary.mode(result: Result): Mode = result.session.counting.mode.takeIf { it != Mode.Laps || laps.isNotEmpty() }?.takeIf { it != Mode.Sprint || sprints.isNotEmpty() } ?: Mode.All

/** A lap or an attempt; the best one stands out. */
@Composable
private fun Line(name: String, small: String, value: String, best: Boolean, last: Boolean) {
    val ground = LocalGround.current
    Column(Modifier.padding(horizontal = 24.dp)) {
        HorizontalDivider(color = ground.line)
        Row(Modifier.fillMaxWidth().height(54.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(name, color = ground.on, fontSize = 17.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(small, color = ground.on, fontSize = 15.sp)
            Text(
                value, color = if (best) ground.onKey else ground.on, style = numberStyle(20.sp),
                modifier = if (best) Modifier.background(ground.key, RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = 5.dp) else Modifier.padding(horizontal = 12.dp),
            )
        }
        if (last) HorizontalDivider(color = ground.line)
    }
}

/** The whole day in one bar, and how long one really rode. */
@Composable
private fun DayCard(result: Result) {
    val ground = LocalGround.current
    val summary = result.summary
    val context = LocalContext.current
    val lifts = summary.parts.filter { it.kind == SegmentKind.Lift }
    val riding = summary.parts.filter { it.kind != SegmentKind.Lift }.sumOf { it.endMs - it.startMs }
    val lifted = lifts.sumOf { it.endMs - it.startMs }
    val rest = ground.on.copy(alpha = 0.18f)
    val up = ground.on.copy(alpha = 0.6f)
    Column(Modifier.padding(horizontal = 24.dp).padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.day_review), color = ground.on, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
        DayStrip(summary.parts, summary.startMs, result.session.endMs, ground.key, up, rest, Modifier.fillMaxWidth().height(34.dp))
        val clock = android.text.format.DateFormat.getTimeFormat(context)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(clock.format(java.util.Date(summary.startMs)), color = ground.on, fontSize = 14.sp)
            Text(clock.format(java.util.Date(result.session.endMs)), color = ground.on, fontSize = 14.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Key(ground.key, stringResource(R.string.day_riding), SpeedFormat.minutes(riding))
            if (lifted > 0) Key(up, stringResource(S.string.uphill), SpeedFormat.minutes(lifted))
            Key(rest, stringResource(R.string.day_break), SpeedFormat.minutes(result.session.endMs - summary.startMs - riding - lifted))
        }
    }
}

@Composable
private fun Key(color: Color, name: String, value: String) {
    val ground = LocalGround.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Box(Modifier.size(12.dp).background(color, CircleShape))
        Column {
            Text(name, color = ground.on, fontSize = 13.sp)
            Text(value, color = ground.on, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

private suspend fun share(context: Context, result: Result, name: String) {
    val file = withContext(Dispatchers.IO) {
        exportFile(context, result, "gpx").apply { writeText(gpxOf(result.session, result.engine.points, "Speedwave, $name")) }
    }
    send(context, file, "application/gpx+xml")
}

private suspend fun sharePicture(context: Context, result: Result, curves: List<Curve>, format: SpeedFormat, ground: Ground, day: ZonedDateTime) {
    val file = withContext(Dispatchers.Default) {
        val picture = ridePicture(context, result, curves, format, ground, day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)))
        exportFile(context, result, "png").apply { outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }
    send(context, file, "image/png")
}

private fun exportFile(context: Context, result: Result, ending: String): File {
    val folder = File(context.cacheDir, "export").apply { mkdirs() }
    folder.listFiles()?.forEach { it.delete() }
    val stamp = Instant.ofEpochMilli(result.session.startMs).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm"))
    return File(folder, "speedwave-$stamp.$ending")
}

private fun send(context: Context, file: File, type: String) {
    val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
    val send = Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // With this the share sheet shows the picture itself.
    send.clipData = ClipData.newRawUri(null, uri)
    context.startActivity(Intent.createChooser(send, null))
}
