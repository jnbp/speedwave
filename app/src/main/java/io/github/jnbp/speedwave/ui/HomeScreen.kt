package io.github.jnbp.speedwave.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jnbp.speedwave.R
import io.github.jnbp.speedwave.core.Mode
import io.github.jnbp.speedwave.core.Profile
import io.github.jnbp.speedwave.core.Settings
import io.github.jnbp.speedwave.core.SpeedFormat
import io.github.jnbp.speedwave.shared.Entry
import io.github.jnbp.speedwave.shared.MiniChart
import io.github.jnbp.speedwave.shared.OtherDevice
import io.github.jnbp.speedwave.shared.Sky
import io.github.jnbp.speedwave.shared.Speedwave
import io.github.jnbp.speedwave.shared.Store
import io.github.jnbp.speedwave.shared.TextFont
import io.github.jnbp.speedwave.shared.dayNowText
import io.github.jnbp.speedwave.shared.flatWheel
import io.github.jnbp.speedwave.shared.label
import io.github.jnbp.speedwave.shared.limitText
import io.github.jnbp.speedwave.shared.nearest
import io.github.jnbp.speedwave.shared.numberStyle
import io.github.jnbp.speedwave.shared.rememberWheel
import io.github.jnbp.speedwave.shared.text
import io.github.jnbp.speedwave.shared.wheelNumber
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import io.github.jnbp.speedwave.shared.R as S

@Composable
fun HomeScreen(settings: Settings, onStart: (Int) -> Unit, onOpen: (String) -> Unit, onSettings: () -> Unit, onTest: () -> Unit, onReview: () -> Unit, onDay: () -> Unit) {
    val history by Store.history.collectAsStateWithLifecycle()
    val format = SpeedFormat(settings.unit)
    val ground = LocalGround.current
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(start = 24.dp, end = 12.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold)
                // Of the activity chosen: a bike's best does not drown in a car's.
                val one = settings.profile != Profile.None
                history?.filter { !one || it.profile == settings.profile }?.maxByOrNull { it.max }?.let {
                    val best = "${format.fine(it.max)} ${format.unit.label}"
                    Text(
                        if (one) stringResource(R.string.best_of, stringResource(settings.profile.label), best) else stringResource(R.string.your_best, best),
                        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (!history.isNullOrEmpty()) {
                IconButton(onClick = onReview, modifier = Modifier.size(52.dp)) { Icon(painterResource(R.drawable.ic_review), stringResource(R.string.review)) }
            }
            IconButton(onClick = onSettings, modifier = Modifier.size(52.dp)) {
                Icon(painterResource(R.drawable.ic_settings), stringResource(S.string.settings))
            }
        }
        val offer by OtherDevice.offer.collectAsStateWithLifecycle()
        val declined by OtherDevice.declined.collectAsStateWithLifecycle()
        if (offer != OtherDevice.Offer.None && !declined) WatchOffer(offer)
        val entries = history
        if (entries != null && entries.isEmpty()) {
            FirstRide(Modifier.weight(1f))
        } else {
            LazyColumn(
                Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(entries.orEmpty(), key = { it.id }) { EntryRow(it, format, Modifier.animateItem()) { onOpen(it.id) } }
            }
        }
        StartPanel(settings, onStart, onTest, onDay)
    }
}

/** What is counted and for how long, and the button that starts it. The wheel ends in a whole day: then the sky comes up behind it. */
@Composable
private fun StartPanel(settings: Settings, onStart: (Int) -> Unit, onTest: () -> Unit, onDay: () -> Unit) {
    val context = LocalContext.current
    val resources = context.resources
    val ground = LocalGround.current
    val choices = Settings.LIMIT_CHOICES
    val wheel = rememberWheel(choices.size, nearest(choices, settings.limitMinutes), fine = true)
    // Changed on the watch or in the settings.
    LaunchedEffect(settings.limitMinutes) { nearest(choices, settings.limitMinutes).let { if (it != wheel.index && !wheel.held) wheel.go(it) } }
    val index = wheel.index
    LaunchedEffect(index) {
        delay(350)
        if (nearest(choices, settings.limitMinutes) != index) Store.change(Settings.LIMIT, choices[index].toString())
    }
    val day = (wheel.position - (choices.size - 2)).coerceIn(0f, 1f)
    val time by produceState(0f, day > 0f) { while (day > 0f) withFrameMillis { value = it / 1000f } }
    val ink = lerp(ground.on, Color.White, day)
    val measurer = rememberTextMeasurer(cacheSize = 24)
    val end = if (settings.dayEnd < 0) Sky.TO else settings.dayEnd
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp)).background(ground.color).drawBehind {
            if (day > 0f) with(Sky) { sky(end.toFloat(), time, center, 0f, 6.dp.toPx(), alpha = day, shade = 0.22f, sunAt = Offset(size.width * 0.9f, size.height * (0.28f + 0.4f * (1f - day)))) }
        }.navigationBarsPadding().padding(top = 14.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            Pill(stringResource(settings.mode.label), ink, Mode.entries, { it == settings.mode }, { stringResource(it.label) }, { stringResource(it.text) }) { Store.change(Settings.MODE, it.id) }
            if (settings.mode == Mode.Sprint) {
                val unit = settings.unit.label
                Pill("0–${settings.sprintTarget} $unit", ink, Settings.SPRINT_CHOICES, { it == settings.sprintTarget }, { "0–$it $unit" }) { Store.change(Settings.SPRINT, it.toString()) }
            }
            Pill(stringResource(settings.profile.label), ink, Profile.entries, { it == settings.profile }, { stringResource(it.label) }) {
                Store.change(Settings.PROFILE, it.id)
                // The sport proposes what to count; it can be changed again right away.
                Store.change(Settings.MODE, it.mode.id)
            }
        }
        if (Speedwave.isDebug) TextButton(onClick = onTest, modifier = Modifier.height(44.dp)) { Text(stringResource(S.string.test_start), color = ink, fontSize = 15.sp) }
        // What stands under the mark right now; [index] is where the wheel will come to rest.
        val passing by remember { derivedStateOf { wheel.position.roundToInt().coerceIn(choices.indices) } }
        val whole = choices[passing] == Settings.DAY
        Row(
            Modifier.padding(top = 10.dp).clip(RoundedCornerShape(22.dp)).then(if (whole) Modifier.clickable(onClick = onDay) else Modifier).padding(horizontal = 16.dp).height(46.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Rolls on in the direction the wheel turns.
            AnimatedContent(
                passing, contentAlignment = Alignment.Center, label = "duration",
                transitionSpec = {
                    val way = if (targetState > initialState) 1 else -1
                    (slideInHorizontally(spring(0.7f, 700f)) { way * it / 2 } + fadeIn(tween(110)) + scaleIn(spring(0.6f, 700f), 0.8f))
                        .togetherWith(slideOutHorizontally(spring(1f, 900f)) { -way * it / 2 } + fadeOut(tween(90)))
                        .using(SizeTransform(clip = false) { _, _ -> spring(0.8f, 700f) })
                },
            ) { Text(limitText(resources, choices[it]), color = ink, fontSize = 25.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) }
            if (whole) {
                Text(dayNowText(context, settings.dayEnd), color = ink, fontSize = 17.sp, maxLines = 1)
                Icon(painterResource(R.drawable.ic_expand), stringResource(S.string.day_end), Modifier.size(20.dp), tint = ink)
            }
        }
        val spoken = limitText(resources, choices[index])
        BoxWithConstraints(
            Modifier.fillMaxWidth().height(76.dp).semantics {
                contentDescription = resources.getString(S.string.duration_setting)
                stateDescription = spoken
                progressBarRangeInfo = ProgressBarRangeInfo(index.toFloat(), 0f..(choices.size - 1f), choices.size - 2)
                setProgress { wheel.go(it.roundToInt()); true }
            },
        ) {
            val spacing = with(LocalDensity.current) { 78.dp.toPx() }
            val wide = constraints.maxWidth
            Canvas(
                Modifier.fillMaxSize()
                    .draggable(
                        rememberDraggableState { wheel.pull(-it / spacing) }, Orientation.Horizontal,
                        onDragStopped = { velocity -> wheel.fling(-velocity / spacing) },
                    )
                    .pointerInput(Unit) { detectTapGestures { wheel.go((wheel.position + (it.x - wide / 2f) / spacing).roundToInt()) } },
            ) {
                flatWheel(
                    wheel.position, choices.map { wheelNumber(resources, it) + if (it >= 60 && it != Settings.DAY) " h" else "" }, spacing, ink, lerp(ground.key, Color(0xFFFFE0B8), day),
                    measurer, TextStyle(fontFamily = TextFont, fontSize = 16.sp, fontWeight = FontWeight.SemiBold), wheel.kick,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        // Squeezes a little under the finger.
        val touch = remember { MutableInteractionSource() }
        val pressed by touch.collectIsPressedAsState()
        val corner by animateDpAsState(if (pressed) 20.dp else 36.dp, spring(dampingRatio = 0.5f, stiffness = 600f), label = "corner")
        Button(
            // Where the wheel comes to rest, even if it still turns.
            onClick = { onStart(choices[wheel.index]) },
            interactionSource = touch,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(88.dp),
            shape = RoundedCornerShape(corner),
            colors = ButtonDefaults.buttonColors(containerColor = lerp(ground.key, Color(0xFFFFE0B8), day), contentColor = lerp(ground.onKey, Color(0xFF2B1452), day)),
        ) { Text(stringResource(S.string.start), fontSize = 32.sp, fontWeight = FontWeight.SemiBold) }
    }
}

/** What is chosen, on a pill; a tap shows the others. */
@Composable
private fun <T> Pill(
    title: String, ink: Color, all: List<T>, chosen: (T) -> Boolean, label: @Composable (T) -> String, more: (@Composable (T) -> String)? = null, onPick: (T) -> Unit,
) {
    Box {
        var choosing by remember { mutableStateOf(false) }
        Row(
            Modifier.clip(RoundedCornerShape(24.dp)).background(ink.copy(alpha = 0.16f)).clickable(role = Role.DropdownList) { choosing = true }.height(48.dp).padding(start = 18.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, color = ink, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            Icon(painterResource(R.drawable.ic_expand), null, Modifier.padding(start = 4.dp).size(20.dp), tint = ink)
        }
        DropdownMenu(choosing, onDismissRequest = { choosing = false }, shape = RoundedCornerShape(24.dp)) {
            all.forEach { item ->
                DropdownMenuItem(
                    text = {
                        Column(Modifier.padding(vertical = if (more != null) 6.dp else 0.dp).widthIn(max = 280.dp)) {
                            Text(label(item), fontSize = 17.sp, fontWeight = if (chosen(item)) FontWeight.Bold else FontWeight.Normal)
                            if (more != null) Text(more(item), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    onClick = {
                        choosing = false
                        onPick(item)
                    },
                )
            }
        }
    }
}

/** A watch without Speedwave is connected. Shown until "not now". */
@Composable
private fun WatchOffer(offer: OtherDevice.Offer) {
    val context = LocalContext.current
    val asking = offer == OtherDevice.Offer.Missing
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp),
    ) {
        Column(Modifier.padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 6.dp)) {
            Text(
                stringResource(
                    when (offer) {
                        OtherDevice.Offer.Opened -> S.string.look_watch
                        OtherDevice.Offer.Failed -> S.string.offer_failed
                        else -> S.string.offer_watch
                    },
                ),
                style = MaterialTheme.typography.titleMedium,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { OtherDevice.decline(context) }) { Text(stringResource(if (asking) S.string.not_now else S.string.ok), fontSize = 16.sp) }
                if (asking) TextButton(onClick = { OtherDevice.open(context) }) { Text(stringResource(S.string.get_on_watch), fontSize = 16.sp) }
            }
        }
    }
}

@Composable
private fun EntryRow(entry: Entry, format: SpeedFormat, modifier: Modifier, onClick: () -> Unit) {
    val day = Instant.ofEpochMilli(entry.startMs).atZone(ZoneId.systemDefault())
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(24.dp), modifier = modifier.fillMaxWidth()) {
        Row(
            Modifier.clickable(onClick = onClick).padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    listOfNotNull(
                        entry.profile.takeIf { it != Profile.None }?.let { stringResource(it.label) },
                        format.distance(entry.distance),
                    ).joinToString(", "),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            MiniChart(entry.shape, LocalSpeedColors.current.accent.copy(alpha = 0.55f), Modifier.size(84.dp, 40.dp))
            Text(format.fine(entry.max), style = numberStyle(26.sp))
        }
    }
}
