package io.github.jnbp.speedwave.wear

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.BatteryManager
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.wear.compose.foundation.AmbientMode
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.foundation.pager.VerticalPager
import androidx.wear.compose.foundation.pager.rememberPagerState
import androidx.wear.compose.foundation.rememberAmbientModeManager
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.FilledTonalIconButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import androidx.wear.compose.material3.VerticalPageIndicator
import androidx.wear.compose.material3.VerticalPagerScaffold
import io.github.jnbp.speedwave.core.LiveState
import io.github.jnbp.speedwave.core.MainView
import io.github.jnbp.speedwave.core.Metric
import io.github.jnbp.speedwave.core.Settings
import io.github.jnbp.speedwave.core.Source
import io.github.jnbp.speedwave.core.SpeedFormat
import io.github.jnbp.speedwave.core.scaleEnd
import io.github.jnbp.speedwave.shared.DeviceNotes
import io.github.jnbp.speedwave.shared.Dial
import io.github.jnbp.speedwave.shared.Link
import io.github.jnbp.speedwave.shared.OtherDevice
import io.github.jnbp.speedwave.shared.OutlineChart
import io.github.jnbp.speedwave.shared.Recorder
import io.github.jnbp.speedwave.shared.RunChart
import io.github.jnbp.speedwave.shared.SelfTest
import io.github.jnbp.speedwave.shared.Store
import io.github.jnbp.speedwave.shared.Wish
import io.github.jnbp.speedwave.shared.TrailMap
import io.github.jnbp.speedwave.shared.label
import io.github.jnbp.speedwave.shared.limitText
import io.github.jnbp.speedwave.shared.rememberGrowth
import io.github.jnbp.speedwave.shared.numberStyle
import io.github.jnbp.speedwave.shared.roundPlace
import io.github.jnbp.speedwave.shared.text
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.drop
import java.util.Date
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import io.github.jnbp.speedwave.shared.R as S

private const val START = "start"
private const val LIVE = "live"
private const val SETTINGS = "settings"
private const val RESULT = "result:"
private const val HISTORY = "history"
private const val DURATION = "duration"
private const val LIMIT = "limit"
private const val INTRO = "intro"

/** Followed by the name of a [Setting]. */
private const val SETTING = "setting:"

@Composable
fun WatchApp(asked: MutableStateFlow<Wish?>) {
    val context = LocalContext.current
    val live by Recorder.shown.collectAsStateWithLifecycle()
    val mirror by Recorder.mirror.collectAsStateWithLifecycle()
    val finished by Recorder.finished.collectAsStateWithLifecycle()
    val settings by Store.settings.collectAsStateWithLifecycle()
    val request by asked.collectAsStateWithLifecycle()
    var page by rememberSaveable { mutableStateOf(if (DeviceNotes.introSeen(context)) START else INTRO) }
    var denied by remember { mutableStateOf(false) }
    // Android does not ask any more: only its settings can allow it.
    var blocked by remember { mutableStateOf(false) }
    var testNext by remember { mutableStateOf(false) }
    var joinId by remember { mutableStateOf<String?>(null) }
    var minutes by remember { mutableIntStateOf(0) }
    val ambient = rememberAmbientModeManager().currentAmbientMode is AmbientMode.Ambient

    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val test = testNext
        testNext = false
        denied = !Recorder.hasPermission(context)
        blocked = denied && (context as? Activity)?.let { ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.ACCESS_FINE_LOCATION) } == false
        if (!denied) if (test) SelfTest.start(context) else Recorder.start(context, joinId, minutes = minutes)
    }

    fun start(join: String? = null, forMinutes: Int = settings.limitMinutes) {
        joinId = join
        minutes = forMinutes
        if (Recorder.hasPermission(context)) Recorder.start(context, join, minutes = forMinutes)
        else permissions.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.POST_NOTIFICATIONS))
    }

    fun startTest() {
        if (Recorder.hasPermission(context)) SelfTest.start(context) else {
            testNext = true
            permissions.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }

    LaunchedEffect(request) {
        request?.let { wish ->
            if (wish.join != null) { if (!Recorder.running) start(wish.join) } else if (live == null) start()
            asked.value = null
        }
    }
    LaunchedEffect(mirror?.sessionId, settings.measureBoth) {
        val other = mirror
        if (settings.measureBoth && other != null && !Recorder.running && Recorder.hasPermission(context)) Recorder.start(context, other.sessionId)
    }
    LaunchedEffect(live != null) {
        if (live != null) page = LIVE else if (page == LIVE) page = START
    }
    LaunchedEffect(finished) {
        finished?.let {
            if (!SelfTest.running) page = RESULT + it
            Recorder.finished.value = null
        }
    }
    LaunchedEffect(Unit) { OtherDevice.look(context, onWatch = true) }
    val offer by OtherDevice.offer.collectAsStateWithLifecycle()
    val declined by OtherDevice.declined.collectAsStateWithLifecycle()
    // Dimmed, one look a minute is enough; that saves working the values out every second.
    val looking = !ambient || settings.ambient == Metric.Speed
    LifecycleStartEffect(looking) {
        if (looking) Recorder.viewers++
        onStopOrDispose { if (looking) Recorder.viewers-- }
    }
    // Back from the system settings with the permission.
    LifecycleStartEffect(Unit) {
        if (Recorder.hasPermission(context)) denied = false
        onStopOrDispose { }
    }
    BackHandler(enabled = page == START && denied) { denied = false }
    BackHandler(enabled = page != START && page != LIVE && page != INTRO) {
        page = if (page.startsWith(SETTING)) SETTINGS else if (live != null) LIVE else START
    }

    // The clock makes room as soon as a list is scrolled.
    var scrolled by remember(page) { mutableStateOf(false) }
    // Kept here, so the list stands where it was when a setting closes.
    val settingsList = rememberScalingLazyListState(initialCenterItemIndex = 0)
    val state = live
    val tested by SelfTest.view.collectAsStateWithLifecycle()
    val dialFillsTheRim = page == LIVE && state != null && !ambient && (tested ?: settings.view(Source.Watch)) == MainView.Dial && !settings.dialRim
    val report by SelfTest.report.collectAsStateWithLifecycle()
    report?.let {
        BackHandler { SelfTest.close(kept = false) }
        AppScaffold {
            SelfTestPage(it) { kept ->
                page = if (kept) RESULT + it.sessionId else START
                SelfTest.close(kept)
            }
        }
        return
    }
    AppScaffold(timeText = { if (!dialFillsTheRim && !scrolled) TimeText() }) {
        when {
            page == LIVE && state != null ->
                if (ambient) AmbientPage(state, settings) else LivePages(state, settings, onSettings = { page = SETTINGS })
            page == SETTINGS -> SettingsPage(settings, settingsList, onScrolled = { scrolled = it }, onTest = { startTest() }) { page = SETTING + it.name }
            page.startsWith(SETTING) -> SettingPage(Setting.valueOf(page.removePrefix(SETTING)), settings, onScrolled = { scrolled = it }) { page = SETTINGS }
            // The same choice as on the phone's start page: kept, and shared with the phone.
            page == LIMIT -> WheelPage(S.string.how_long, Settings.LIMIT_CHOICES, settings.limitMinutes, { limitText(context.resources, it) }, S.string.set) {
                Store.change(Settings.LIMIT, it.toString())
                page = START
            }
            page == DURATION -> WheelPage(S.string.how_long, Settings.LIMIT_CHOICES, settings.limitMinutes, { limitText(context.resources, it) }, S.string.start) { start(forMinutes = it) }
            page == INTRO -> IntroPages {
                DeviceNotes.setIntroSeen(context)
                page = if (live != null) LIVE else START
            }
            page == HISTORY -> HistoryPage(settings, onScrolled = { scrolled = it }) { page = RESULT + it }
            page.startsWith(RESULT) -> ResultPage(page.removePrefix(RESULT), settings, onScrolled = { scrolled = it }) { page = if (live != null) LIVE else START }
            offer != OtherDevice.Offer.None && !declined && !denied -> PhoneOffer(offer)
            else -> StartPage(
                settings, denied,
                onStart = {
                    when {
                        denied && blocked -> runCatching {
                            context.startActivity(Intent(ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                        }
                        settings.askDuration -> page = DURATION
                        else -> start()
                    }
                },
                onLimit = { page = LIMIT }, onHistory = { page = HISTORY }, onSettings = { page = SETTINGS })
        }
    }
}

/** Two pages at the first start: what it is, and the permission. */
@Composable
private fun IntroPages(onDone: () -> Unit) {
    val context = LocalContext.current
    var second by rememberSaveable { mutableStateOf(false) }
    // Whatever the answer is: the start button asks again when it has to.
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onDone() }
    BackHandler(enabled = second) { second = false }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val h = maxHeight
        Ring(if (second) 1f else 0.5f)
        Column(Modifier.padding(top = h * 0.24f).width(maxWidth * 0.68f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                stringResource(if (second) S.string.intro_location else S.string.intro_title), fontSize = sizeOf(h * 0.1f), lineHeight = sizeOf(h * 0.115f),
                fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            )
            Text(
                stringResource(if (second) R.string.intro_location_text else R.string.intro_text), fontSize = sizeOf(h * 0.068f), lineHeight = sizeOf(h * 0.085f),
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(top = h * 0.03f),
            )
        }
        EdgeButton(
            onClick = {
                when {
                    second -> permissions.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.POST_NOTIFICATIONS))
                    Recorder.hasPermission(context) -> onDone()
                    else -> second = true
                }
            },
            buttonSize = EdgeButtonSize.Small, modifier = Modifier.align(Alignment.BottomCenter),
        ) { Text(stringResource(if (second) S.string.allow else S.string.next)) }
    }
}

/** The phone has no Speedwave. Shown until "not now"; the watch measures without it, too. */
@Composable
private fun PhoneOffer(offer: OtherDevice.Offer) {
    val context = LocalContext.current
    val asking = offer == OtherDevice.Offer.Missing
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val h = maxHeight
        Column(Modifier.padding(top = h * 0.2f, start = 24.dp, end = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                stringResource(
                    when (offer) {
                        OtherDevice.Offer.Opened -> S.string.look_phone
                        OtherDevice.Offer.Failed -> S.string.offer_failed
                        else -> S.string.offer_phone
                    },
                ),
                fontSize = 15.sp, textAlign = TextAlign.Center,
            )
            if (asking) {
                Button(onClick = { OtherDevice.open(context) }, modifier = Modifier.padding(top = 10.dp).fillMaxWidth()) {
                    Text(stringResource(S.string.get_on_phone), textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.fillMaxWidth())
                }
            }
        }
        EdgeButton(
            onClick = { OtherDevice.decline(context) }, buttonSize = EdgeButtonSize.Small, colors = ButtonDefaults.filledTonalButtonColors(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) { Text(stringResource(if (asking) S.string.not_now else S.string.ok)) }
    }
}

@Composable
private fun StartPage(settings: Settings, denied: Boolean, onStart: () -> Unit, onLimit: () -> Unit, onHistory: () -> Unit, onSettings: () -> Unit) {
    val history by Store.history.collectAsStateWithLifecycle()
    val format = SpeedFormat(settings.unit)
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val h = maxHeight
        val w = maxWidth
        if (denied) {
            Text(
                stringResource(S.string.location_needed), fontSize = 13.sp, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = h * 0.16f, start = 22.dp, end = 22.dp),
            )
            EdgeButton(onClick = onStart, buttonSize = EdgeButtonSize.Small, modifier = Modifier.align(Alignment.BottomCenter)) { Text(stringResource(S.string.allow)) }
            return@BoxWithConstraints
        }
        val recent = remember(history) { Store.recent(history) }
        StartRing(recent?.second?.let { format.value(it.max) } ?: 0f)
        Button(
            onClick = onStart,
            modifier = Modifier.padding(top = h * 0.165f).width(w * 0.68f).height(h * 0.32f),
            shape = RoundedCornerShape(h * 0.13f),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
        ) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(S.string.start), fontSize = sizeOf(h * 0.13f), lineHeight = sizeOf(h * 0.145f), fontWeight = FontWeight.SemiBold, maxLines = 1)
                recent?.let { (label, best) ->
                    Text("${stringResource(label)} ${format.fine(best.max)}", fontSize = sizeOf(h * 0.058f), lineHeight = sizeOf(h * 0.07f), fontWeight = FontWeight.Medium, maxLines = 1)
                }
            }
        }
        // How long "Start" runs.
        Button(
            onClick = onLimit,
            modifier = Modifier.padding(top = h * 0.505f).width(w * 0.62f).height(h * 0.185f),
            colors = ButtonDefaults.filledTonalButtonColors(),
            contentPadding = PaddingValues(horizontal = 8.dp),
        ) {
            Text(
                limitText(LocalContext.current.resources, settings.limitMinutes), fontSize = sizeOf(h * 0.072f), fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.fillMaxWidth(),
            )
        }
        Row(Modifier.padding(top = h * 0.71f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!history.isNullOrEmpty()) {
                FilledTonalIconButton(onClick = onHistory, modifier = Modifier.size(h * 0.215f)) {
                    Icon(painterResource(R.drawable.ic_history), stringResource(R.string.history), Modifier.size(22.dp))
                }
            }
            FilledTonalIconButton(onClick = onSettings, modifier = Modifier.size(h * 0.215f)) {
                Icon(painterResource(R.drawable.ic_settings), stringResource(S.string.settings), Modifier.size(22.dp))
            }
        }
    }
}

/** The dial at rest round the start page, lit up to the best of the last days. */
@Composable
private fun StartRing(max: Float) = Ring(max / scaleEnd(max).coerceAtLeast(30))

/** Ticks round the edge, lit up to [share] of the way. Free at the top for the clock and below for a button. */
@Composable
internal fun Ring(share: Float) {
    val colors = LocalSpeedColors.current
    val shown by animateFloatAsState(share, spring(dampingRatio = 0.8f, stiffness = 200f), label = "ring")
    val growth = rememberGrowth(millis = 900)
    Canvas(Modifier.fillMaxSize()) {
        val ticks = (RING_FROM..RING_TO step RING_STEP).toList()
        val all = ticks.reversed().map { -it } + ticks
        val last = (shown * growth * all.size).roundToInt() - 1
        val outer = size.minDimension / 2 - 3.dp.toPx()
        all.forEachIndexed { i, degrees ->
            val angle = Math.toRadians(degrees.toDouble())
            val long = i == last
            fun at(radius: Float) = Offset(center.x + radius * sin(angle).toFloat(), center.y - radius * cos(angle).toFloat())
            drawLine(
                if (long) colors.mark else if (i < last) colors.accent else colors.dim,
                at(outer), at(outer - (if (long) 12.dp else 7.dp).toPx()), (if (long) 3.6.dp else 2.2.dp).toPx(), StrokeCap.Round,
            )
        }
    }
}

private const val RING_FROM = 30
private const val RING_TO = 122
private const val RING_STEP = 4

/** The four views of the phone and the settings, one above the other: swipe or turn the crown. */
@Composable
private fun LivePages(state: LiveState, settings: Settings, onSettings: () -> Unit) {
    val format = SpeedFormat(settings.unit)
    val mirrored = state.source != Source.Watch
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner, mirrored) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var second = 0
            while (true) {
                now = System.currentTimeMillis()
                if (mirrored && second++ % 5 == 0) Link.askForLive()
                delay(1000 - now % 1000)
            }
        }
    }
    val views = MainView.entries
    val pager = rememberPagerState(initialPage = views.indexOf(settings.view(Source.Watch))) { views.size + 1 }
    val tested by SelfTest.view.collectAsStateWithLifecycle()
    LaunchedEffect(tested) { tested?.let { pager.animateScrollToPage(views.indexOf(it)) } }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.drop(1).collect { index -> views.getOrNull(index).takeIf { !SelfTest.running }?.let { Store.change(Settings.viewKey(Source.Watch), it.id) } }
    }
    Box(Modifier.fillMaxSize()) {
        // At rest the dots would lie on the scale of a dial that fills the watch.
        val clear = views.getOrNull(pager.currentPage) == MainView.Dial && !settings.dialRim && !pager.isScrollInProgress
        VerticalPagerScaffold(pagerState = pager, pageIndicator = { if (!clear) VerticalPageIndicator(pagerState = pager) }) {
            VerticalPager(state = pager) { index ->
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    when (views.getOrNull(index)) {
                        null -> Column(Modifier.align(Alignment.Center).offset(y = (-14).dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (state.endsMs > 0) {
                                Text(stringResource(S.string.ends_at, DateFormat.getTimeFormat(LocalContext.current).format(Date(state.endsMs))), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            }
                            Button(
                                onClick = onSettings, modifier = Modifier.height(60.dp), colors = ButtonDefaults.filledTonalButtonColors(),
                                icon = { Icon(painterResource(R.drawable.ic_settings), null, Modifier.size(24.dp)) },
                            ) { Text(stringResource(S.string.settings), fontSize = 17.sp) }
                        }
                        MainView.Dial -> DialPage(state, settings, format, now, maxHeight)
                        MainView.Number -> NumberPage(state, format, maxHeight)
                        MainView.Curve -> CurvePage(state, format, maxHeight)
                        MainView.Map -> MapPage(state, format, maxHeight)
                    }
                }
            }
        }
        val stale = mirrored && now - state.sentMs > 25_000
        val hint = when {
            state.askStop -> stringResource(S.string.ask_title)
            stale -> stringResource(S.string.link_lost)
            else -> null
        }
        if (hint != null && !state.askStop) {
            Text(
                hint, fontSize = 13.sp, color = MaterialTheme.colorScheme.tertiary, textAlign = TextAlign.Center, maxLines = 2,
                modifier = Modifier.align(Alignment.Center).offset(y = (-46).dp).padding(horizontal = 40.dp),
            )
        }
        if (state.askStop) {
            Button(
                onClick = { Recorder.goOn() }, modifier = Modifier.align(Alignment.Center).height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary, contentColor = MaterialTheme.colorScheme.onTertiary),
            ) { Text(stringResource(S.string.go_on), fontSize = 18.sp) }
        }
        EdgeButton(
            // Within reach, but quiet: the speed is what counts.
            onClick = { Recorder.stop() }, buttonSize = EdgeButtonSize.ExtraSmall, modifier = Modifier.align(Alignment.BottomCenter),
            colors = ButtonDefaults.filledTonalButtonColors(),
        ) { Text(stringResource(S.string.stop), fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun sizeOf(height: Dp): TextUnit = with(LocalDensity.current) { height.toSp() }

@Composable
private fun Speed(state: LiveState, format: SpeedFormat, height: Dp, modifier: Modifier = Modifier) {
    val spoken = "${format.live(state.speed)} ${format.unit.label}"
    Text(
        format.live(state.speed), style = numberStyle(sizeOf(height)), maxLines = 1, softWrap = false,
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = if (state.hasFix) 1f else 0.35f),
        modifier = modifier.clearAndSetSemantics { contentDescription = spoken },
    )
}

@Composable
private fun MaxLine(state: LiveState, format: SpeedFormat, height: Dp) {
    val line = sizeOf(height * 1.25f)
    if (!state.hasFix) {
        // In place of the maximum, which there is none of yet.
        Text(stringResource(if (state.source == Source.Watch && Recorder.gpsOff(LocalContext.current)) S.string.gps_off else S.string.waiting_gps), fontSize = sizeOf(height), lineHeight = line, fontWeight = FontWeight.Medium, color = LocalSpeedColors.current.mark, maxLines = 1)
        return
    }
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(S.string.max_short), fontSize = sizeOf(height), lineHeight = line, fontWeight = FontWeight.Medium)
        Text(format.fine(state.max), fontSize = sizeOf(height), lineHeight = line, fontWeight = FontWeight.SemiBold, color = LocalSpeedColors.current.mark)
        Text(format.unit.label, fontSize = sizeOf(height), lineHeight = line, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun DialPage(state: LiveState, settings: Settings, format: SpeedFormat, now: Long, h: Dp) {
    val rim = settings.dialRim
    Dial(
        speed = format.value(state.speed),
        max = format.value(state.max),
        style = settings.dial,
        fill = settings.dialFill,
        colors = LocalSpeedColors.current,
        numberSize = sizeOf(h * if (rim) 0.055f else 0.064f),
        thickness = h * 0.0105f,
        modifier = Modifier.fillMaxSize(),
        sweep = state.max == 0f && now - state.startMs < 4_000,
        place = roundPlace(if (rim) h * 0.095f else 0.dp),
    )
    Column(Modifier.fillMaxSize().padding(top = h * if (rim) 0.28f else 0.19f), horizontalAlignment = Alignment.CenterHorizontally) {
        Speed(state, format, h * if (rim) 0.28f else 0.3f)
        Spacer(Modifier.height(h * 0.01f))
        MaxLine(state, format, h * 0.06f)
        if (!rim) {
            // The rim belongs to the dial: the clock stands inside.
            Text(DateFormat.getTimeFormat(LocalContext.current).format(Date(now)), fontSize = sizeOf(h * 0.066f), lineHeight = sizeOf(h * 0.08f), fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun NumberPage(state: LiveState, format: SpeedFormat, h: Dp) {
    val short = format.live(state.speed).length < 3
    Column(Modifier.fillMaxSize().padding(top = h * if (short) 0.12f else 0.18f), horizontalAlignment = Alignment.CenterHorizontally) {
        Speed(state, format, h * if (short) 0.45f else 0.34f)
        MaxLine(state, format, h * 0.07f)
    }
}

@Composable
private fun CurvePage(state: LiveState, format: SpeedFormat, h: Dp) {
    Column(Modifier.fillMaxSize().padding(top = h * 0.12f), horizontalAlignment = Alignment.CenterHorizontally) {
        Speed(state, format, h * 0.23f)
        RunChart(
            state.current, state.best, format.unit, LocalSpeedColors.current,
            Modifier.fillMaxWidth(0.78f).height(h * 0.31f), dot = 5.dp, headroom = 6.dp,
        )
    }
}

@Composable
private fun MapPage(state: LiveState, format: SpeedFormat, h: Dp) {
    val colors = LocalSpeedColors.current
    Row(Modifier.fillMaxSize().padding(top = h * 0.15f, start = h * 0.09f, end = h * 0.1f), verticalAlignment = Alignment.Top) {
        Box(Modifier.width(h * 0.34f).height(h * 0.54f), contentAlignment = Alignment.Center) { Speed(state, format, h * 0.2f) }
        TrailMap(state.trail, colors.front, colors.back, Color.White, Modifier.weight(1f).height(h * 0.54f).padding(8.dp))
    }
}

/** Dimmed: few lit pixels, and nothing that would be out of date before the next look. */
@Composable
private fun AmbientPage(state: LiveState, settings: Settings) {
    val context = LocalContext.current
    val format = SpeedFormat(settings.unit)
    // The values stand still between two minutes, unless the live speed was chosen.
    val minute = System.currentTimeMillis() / 60_000
    val shown = remember(if (settings.ambient == Metric.Speed) state.sentMs / 5_000 else minute, settings.ambient, settings.unit) { state }
    val battery = remember(minute) { context.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) }
    val soft = Color(0xFFC9C3D1)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val h = maxHeight
        val now = System.currentTimeMillis()
        val value = settings.ambient.text(shown, format, now, battery)
        Column(Modifier.fillMaxSize().padding(top = h * 0.2f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (settings.ambient == Metric.Speed) format.unit.label else stringResource(settings.ambient.label), color = soft, fontSize = sizeOf(h * 0.062f))
            Text(value, style = numberStyle(sizeOf(h * if (value.length <= 5) 0.28f else 0.17f), 400), color = Color(0xFFDAD4E2), maxLines = 1, softWrap = false)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                settings.ambientSmall.filter { it != settings.ambient }.take(2).forEach {
                    Text(it.text(shown, format, now, battery), color = soft, fontSize = sizeOf(h * 0.068f), maxLines = 1)
                }
            }
            (shown.current ?: shown.best)?.let {
                Spacer(Modifier.height(h * 0.04f))
                OutlineChart(it.speeds.asList(), Color(0xFF8E8799), Modifier.fillMaxWidth(0.55f).height(h * 0.13f))
            }
        }
    }
}
