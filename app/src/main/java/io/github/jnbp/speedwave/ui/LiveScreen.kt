package io.github.jnbp.speedwave.ui

import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import io.github.jnbp.speedwave.R
import io.github.jnbp.speedwave.core.DialStyle
import io.github.jnbp.speedwave.core.LiveState
import io.github.jnbp.speedwave.core.MainView
import io.github.jnbp.speedwave.core.Mode
import io.github.jnbp.speedwave.core.Settings
import io.github.jnbp.speedwave.core.Source
import io.github.jnbp.speedwave.core.SpeedFormat
import io.github.jnbp.speedwave.shared.ChartText
import io.github.jnbp.speedwave.shared.Dial
import io.github.jnbp.speedwave.shared.DialPlace
import io.github.jnbp.speedwave.shared.Link
import io.github.jnbp.speedwave.shared.Recorder
import io.github.jnbp.speedwave.shared.RunChart
import io.github.jnbp.speedwave.shared.SelfTest
import io.github.jnbp.speedwave.shared.Store
import io.github.jnbp.speedwave.shared.TouchLock
import io.github.jnbp.speedwave.shared.calmSpeed
import io.github.jnbp.speedwave.shared.label
import io.github.jnbp.speedwave.shared.limitText
import io.github.jnbp.speedwave.shared.numberStyle
import io.github.jnbp.speedwave.shared.partText
import kotlinx.coroutines.delay
import io.github.jnbp.speedwave.shared.R as S

@Composable
fun LiveScreen(live: LiveState?, settings: Settings, onSettings: () -> Unit, onJoin: () -> Unit) {
    // Keeps the last picture while the page fades out after "Stop".
    var last by remember { androidx.compose.runtime.mutableStateOf(live) }
    if (live != null) last = live
    val state = last ?: return
    val format = SpeedFormat(settings.unit)
    val mirrored = state.source != Source.Phone
    val tested by SelfTest.view.collectAsStateWithLifecycle()
    val view = tested ?: settings.view(Source.Phone, state.counting.mode)
    val locked by TouchLock.locked.collectAsStateWithLifecycle()

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000 - now % 1000)
        }
    }
    if (mirrored) {
        // Only while this is on the screen: the watch then sends every second.
        val owner = LocalLifecycleOwner.current
        LaunchedEffect(owner) {
            owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    Link.askForLive()
                    delay(5_000)
                }
            }
        }
    }
    val window = LocalActivity.current?.window
    DisposableEffect(settings.keepScreenOn) {
        if (settings.keepScreenOn) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // On top of everything else: it takes the touches meant for what lies behind.
        if (locked) LockedScreen(Modifier.zIndex(1f))
        if (maxWidth > maxHeight) {
            Row(Modifier.fillMaxSize()) {
                Stage(state, view, settings, format, now, mirrored, locked, onSettings, Modifier.weight(1f).fillMaxHeight())
                Panel(state, view, settings, format, mirrored, onJoin, Modifier.width(360.dp).fillMaxHeight().background(LocalGround.current.color))
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Stage(state, view, settings, format, now, mirrored, locked, onSettings, Modifier.weight(1f).fillMaxWidth())
                Panel(state, view, settings, format, mirrored, onJoin, Modifier.fillMaxWidth().background(LocalGround.current.color))
            }
        }
    }
}

@Composable
private fun Stage(
    state: LiveState, view: MainView, settings: Settings, format: SpeedFormat, now: Long, mirrored: Boolean, locked: Boolean, onSettings: () -> Unit, modifier: Modifier,
) {
    Box(modifier) {
        Crossfade(view, label = "view") { shown ->
            when (shown) {
                MainView.Dial -> DialView(state, settings, format)
                MainView.Number -> NumberView(state, settings, format)
                MainView.Curve -> if (state.counting.mode == Mode.All) CurveView(state, settings, format) else ModeView(state, settings, format)
                MainView.Map -> TrackMap(state.trail, null, Modifier.fillMaxSize(), follow = true)
            }
        }
        if (view == MainView.Map) {
            val speed by calmSpeed(state.speed, format, settings.decimal)
            Text(
                speed,
                style = numberStyle(76.sp),
                // Above the credit of the map.
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = 38.dp)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.88f), RoundedCornerShape(28.dp)).padding(horizontal = 20.dp, vertical = 6.dp),
            )
        }
        Row(
            Modifier.statusBarsPadding().fillMaxWidth().padding(start = 24.dp, end = 8.dp, top = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val stale = mirrored && now - state.sentMs > 25_000
            val title = when {
                stale -> stringResource(S.string.link_lost)
                !state.hasFix && view != MainView.Dial -> waiting(state)
                else -> partText(LocalContext.current.resources, state)
            }
            val left = if (state.endsMs > 0) ", " + stringResource(S.string.left, limitText(LocalContext.current.resources, ((state.endsMs - now) / 60_000 + 1).toInt().coerceIn(1, 59).let { if (state.endsMs - now > 3_600_000) 60 * ((state.endsMs - now) / 3_600_000 + 1).toInt() else it })) else ""
            Text(title + left, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(SpeedFormat.duration(state.elapsedMs(now)), style = numberStyle(17.sp))
            // The lock lies here then.
            if (locked) Spacer(Modifier.width(76.dp).height(48.dp)) else {
                IconButton(onClick = { TouchLock.lock() }, modifier = Modifier.padding(start = 4.dp).size(48.dp)) {
                    Icon(painterResource(S.drawable.ic_lock), stringResource(S.string.lock), Modifier.size(22.dp))
                }
                IconButton(onClick = onSettings, modifier = Modifier.size(48.dp)) {
                    Icon(painterResource(R.drawable.ic_settings), stringResource(S.string.settings), Modifier.size(22.dp))
                }
            }
        }
    }
}

/** While there is no fix: searching, or nothing to search with. */
@Composable
private fun waiting(state: LiveState): String =
    stringResource(if (state.source == Source.Phone && Recorder.gpsOff(LocalContext.current)) S.string.gps_off else S.string.waiting_gps)

@Composable
private fun spoken(state: LiveState, format: SpeedFormat): Modifier {
    val text = "${format.live(state.speed)} ${format.unit.label}"
    return Modifier.clearAndSetSemantics { contentDescription = text }
}

@Composable
private fun DialView(state: LiveState, settings: Settings, format: SpeedFormat) {
    val colors = LocalSpeedColors.current
    val speed by calmSpeed(state.speed, format, settings.decimal)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight
        val numberSize = with(androidx.compose.ui.platform.LocalDensity.current) { (minOf(maxWidth, maxHeight * 0.9f) * if (speed.length > 3) 0.34f else 0.46f).toSp() }
        Dial(
            speed = format.value(state.speed),
            max = format.value(state.max),
            style = settings.dial,
            fill = settings.dialFill,
            colors = colors,
            numberSize = 26.sp,
            thickness = 2.6.dp,
            modifier = Modifier.fillMaxSize(),
            sweep = state.max == 0f && System.currentTimeMillis() - state.startMs < 4_000,
        ) {
            if (settings.dial == DialStyle.Rotating && !wide) {
                // Much bigger than the screen: only its top shows, the hills stand in front.
                val radius = size.width * 0.84f
                DialPlace(Offset(size.width / 2, size.height * 0.2f + radius), radius, 62f, 168f)
            } else {
                val radius = minOf(size.width * 0.44f, size.height * 0.4f)
                DialPlace(Offset(size.width / 2, size.height * 0.2f + radius * 0.9f), radius, 112f, 320f)
            }
        }
        Column(
            Modifier.align(Alignment.TopCenter).padding(top = maxHeight * if (wide) 0.3f else 0.36f).then(spoken(state, format)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                speed, style = numberStyle(numberSize), maxLines = 1,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (state.hasFix) 1f else 0.3f),
            )
            Text(if (state.hasFix) format.unit.label else waiting(state), fontSize = 20.sp, fontWeight = FontWeight.Medium)
        }
        if (!wide) {
            RunChart(
                state.current, state.best, format.unit, colors.copy(mark = LocalGround.current.key),
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(maxHeight * 0.2f), dot = 7.dp, headroom = 10.dp,
            )
        }
    }
}

@Composable
private fun NumberView(state: LiveState, settings: Settings, format: SpeedFormat) {
    val text by calmSpeed(state.speed, format, settings.decimal)
    BoxWithConstraints(Modifier.fillMaxSize().then(spoken(state, format)), contentAlignment = Alignment.Center) {
        val size = with(androidx.compose.ui.platform.LocalDensity.current) {
            minOf(maxWidth * (if (text.length > 3) 0.38f else if (text.length > 2) 0.5f else 0.74f), maxHeight * 0.72f).toSp()
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text, style = numberStyle(size), maxLines = 1, softWrap = false)
            Text(format.unit.label, fontSize = 26.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun CurveView(state: LiveState, settings: Settings, format: SpeedFormat) {
    val speed by calmSpeed(state.speed, format, settings.decimal)
    val fastest = stringResource(S.string.fastest_run, -1)
    val labels = ChartText(stringResource(S.string.now)) { fastest.replace("-1", it.toString()) }
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(top = 52.dp)) {
        Row(Modifier.padding(start = 24.dp).then(spoken(state, format)), verticalAlignment = Alignment.Bottom) {
            Text(speed, style = numberStyle(if (speed.length > 3) 112.sp else 148.sp), maxLines = 1)
            Text(format.unit.label, fontSize = 22.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 10.dp, bottom = 26.dp))
        }
        Spacer(Modifier.height(8.dp))
        RunChart(
            state.current, state.best, format.unit, LocalSpeedColors.current.copy(mark = LocalGround.current.key),
            Modifier.weight(1f).fillMaxWidth(), labels = labels, labelSize = 14.sp, grid = true, headroom = 30.dp,
        )
    }
}

@Composable
private fun Panel(state: LiveState, view: MainView, settings: Settings, format: SpeedFormat, mirrored: Boolean, onJoin: () -> Unit, modifier: Modifier) {
    val ground = LocalGround.current
    Column(modifier.navigationBarsPadding().padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.Bottom)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            val tally = state.tally
            when (state.counting.mode) {
                Mode.All -> {
                    Value(stringResource(S.string.maximum), format.fine(state.max))
                    Value(stringResource(S.string.average_moving), format.fine(state.averageMoving))
                    if (state.profile.lifts) Value(stringResource(S.string.descent), format.height(state.descent))
                    else Value(stringResource(S.string.distance), format.distance(state.distance))
                }
                Mode.Descents -> {
                    Value(stringResource(S.string.maximum), format.fine(state.max))
                    Value(stringResource(S.string.down), format.height(tally.drop))
                    Value(stringResource(S.string.distance), format.distance(state.distance))
                }
                Mode.Laps -> {
                    Value(stringResource(S.string.laps), tally.laps.toString())
                    Value(stringResource(S.string.best), if (tally.bestLapMs > 0) SpeedFormat.lap(tally.bestLapMs) else "–")
                    Value(stringResource(S.string.maximum), format.fine(state.max))
                }
                Mode.Sprint -> {
                    Value(stringResource(S.string.attempts), tally.sprints.toString())
                    Value(stringResource(S.string.best_sprint_short), if (tally.bestSprintMs > 0) stringResource(S.string.seconds_short, SpeedFormat.lap(tally.bestSprintMs)) else "–")
                    Value(stringResource(S.string.maximum), format.fine(state.max))
                }
            }
        }
        if (state.askStop) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(S.string.ask_title), color = ground.on, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Button(
                    onClick = { Recorder.goOn() }, modifier = Modifier.height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ground.chip, contentColor = ground.onChip),
                ) { Text(stringResource(S.string.go_on), fontSize = 18.sp) }
            }
        }
        if (mirrored) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 6.dp)) {
                Text(stringResource(S.string.on_watch), color = ground.on, fontSize = 16.sp, modifier = Modifier.weight(1f))
                if (settings.measureBoth) {
                    Button(onClick = onJoin, colors = ButtonDefaults.buttonColors(containerColor = ground.chip, contentColor = ground.onChip)) {
                        Text(stringResource(S.string.measure_here_too))
                    }
                }
            }
        }
        Button(
            onClick = { Recorder.stop() },
            modifier = Modifier.fillMaxWidth().height(80.dp),
            shape = RoundedCornerShape(30.dp),
            colors = ButtonDefaults.buttonColors(containerColor = ground.key, contentColor = ground.onKey),
        ) { Text(stringResource(S.string.stop), fontSize = 25.sp, fontWeight = FontWeight.SemiBold) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val mode = state.counting.mode
            val all = if (mode == Mode.All) MainView.entries else listOf(MainView.Curve) + (MainView.entries - MainView.Curve)
            all.forEach { item ->
                val chosen = item == view
                Box(
                    Modifier.clip(RoundedCornerShape(26.dp)).background(if (chosen) ground.chip else ground.color)
                        .clickable(role = Role.Tab) { Store.change(Settings.viewKey(Source.Phone, mode), item.id) }
                        .height(52.dp).padding(horizontal = if (mode == Mode.All) 18.dp else 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(if (item == MainView.Curve && mode != Mode.All) mode.label else item.label), color = if (chosen) ground.onChip else ground.on, fontSize = 16.sp,
                        fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
fun Value(label: String, value: String) {
    val ground = LocalGround.current
    Column {
        Text(label, color = ground.on, fontSize = 15.sp)
        Text(value, color = ground.on, style = numberStyle(26.sp).copy(lineHeight = 34.sp), maxLines = 1)
    }
}
