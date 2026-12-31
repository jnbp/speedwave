package io.github.jnbp.speedwave.wear

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Picker
import androidx.wear.compose.material3.RadioButton
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.rememberPickerState
import io.github.jnbp.speedwave.core.BuzzWhere
import io.github.jnbp.speedwave.core.DialStyle
import io.github.jnbp.speedwave.core.Metric
import io.github.jnbp.speedwave.core.Mode
import io.github.jnbp.speedwave.core.Profile
import io.github.jnbp.speedwave.core.Settings
import io.github.jnbp.speedwave.core.Source
import io.github.jnbp.speedwave.core.SpeedFormat
import io.github.jnbp.speedwave.core.SpeedUnit
import io.github.jnbp.speedwave.core.VoiceLevel
import io.github.jnbp.speedwave.core.VoiceWhere
import io.github.jnbp.speedwave.core.with
import io.github.jnbp.speedwave.shared.DeviceNotes
import io.github.jnbp.speedwave.shared.Dial
import io.github.jnbp.speedwave.shared.OtherDevice
import io.github.jnbp.speedwave.shared.Speedwave
import io.github.jnbp.speedwave.shared.Store
import io.github.jnbp.speedwave.shared.Voice
import io.github.jnbp.speedwave.shared.dayEndText
import io.github.jnbp.speedwave.shared.label
import io.github.jnbp.speedwave.shared.limitText
import io.github.jnbp.speedwave.shared.nearest
import io.github.jnbp.speedwave.shared.quickText
import io.github.jnbp.speedwave.shared.stillText
import io.github.jnbp.speedwave.shared.text
import io.github.jnbp.speedwave.shared.warnText
import io.github.jnbp.speedwave.shared.R as S

/** What opens from the list of settings, each a page of its own. */
enum class Setting { Profile, Mode, Target, Limit, DayEnd, DayBattery, Quick, Still, Warn, Vibration, Strength, Voice, VoiceLevel, Dial, Unit, AlwaysBig, AlwaysSmall, Lock, Devices }

/** The settings of the phone, every one with its value; a tap opens it. A change shows on both. */
@Composable
fun SettingsPage(settings: Settings, list: ScalingLazyListState, onScrolled: (Boolean) -> Unit, onTest: () -> Unit, onOpen: (Setting) -> Unit) {
    val resources = LocalContext.current.resources
    val on = stringResource(S.string.on)
    val off = stringResource(S.string.off)
    val context = LocalContext.current
    val offer by OtherDevice.offer.collectAsStateWithLifecycle()
    Scrolled(list, onScrolled)
    ScreenScaffold(scrollState = list) { padding ->
        ScalingLazyColumn(state = list, autoCentering = null, contentPadding = padding, modifier = Modifier.fillMaxSize()) {
            item { ListHeader { Text(stringResource(S.string.settings)) } }
            if (Speedwave.isDebug) item {
                Button(onClick = onTest, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(S.string.test_start), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
            }
            row(S.string.profile, { stringResource(settings.profile.label) }) { onOpen(Setting.Profile) }
            row(S.string.mode, { stringResource(settings.mode.label) }) { onOpen(Setting.Mode) }
            if (settings.mode == Mode.Sprint) row(S.string.sprint_target, { "${settings.sprintTarget} ${settings.unit.label}" }) { onOpen(Setting.Target) }
            row(S.string.duration_setting, { limitText(resources, settings.limitMinutes) }) { onOpen(Setting.Limit) }
            row(S.string.whole_day, { dayEndText(context, settings.dayEnd) }) { onOpen(Setting.DayEnd) }
            row(S.string.day_battery, { "${settings.dayBattery} %" }) { onOpen(Setting.DayBattery) }
            row(S.string.quick_start, { quickText(resources, settings.quickChoice) }) { onOpen(Setting.Quick) }
            row(S.string.standstill, { if (settings.autoStop) stillText(resources, settings.stillMinutes ?: 0) else off }) { onOpen(Setting.Still) }
            row(S.string.warn, { warnText(resources, SpeedFormat(settings.unit), settings.warnKmh) }) { onOpen(Setting.Warn) }
            row(S.string.vibration, { if (settings.buzzMax || settings.buzzRecord) stringResource(settings.buzzLevel.label) else off }) { onOpen(Setting.Vibration) }
            row(S.string.voice, { stringResource(settings.voice.label) }) { onOpen(Setting.Voice) }
            row(S.string.lock_heading, { if (settings.lockAtStart(Source.Watch)) on else off }) { onOpen(Setting.Lock) }
            row(S.string.dial, { stringResource(settings.dial.label) }) { onOpen(Setting.Dial) }
            row(S.string.unit, { settings.unit.label }) { onOpen(Setting.Unit) }
            row(S.string.always_big, { stringResource(settings.ambient.label) }) { onOpen(Setting.AlwaysBig) }
            row(S.string.always_small, { settings.ambientSmall.map { stringResource(it.label) }.joinToString(", ").ifEmpty { off } }) { onOpen(Setting.AlwaysSmall) }
            row(S.string.devices, { null }) { onOpen(Setting.Devices) }
            if (offer != OtherDevice.Offer.None) row(S.string.get_on_phone, {
                when (offer) {
                    OtherDevice.Offer.Opened -> stringResource(S.string.look_phone)
                    OtherDevice.Offer.Failed -> stringResource(S.string.offer_failed)
                    else -> null
                }
            }) { OtherDevice.open(context) }
            item {
                // Nothing to tap: the system does it by itself.
                val saved = remember { DeviceNotes.lastBackup(context) }
                Column(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(S.string.backup), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text(
                        if (saved != null) stringResource(S.string.backup_last, saved) else stringResource(S.string.backup_never),
                        fontSize = 14.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item {
                val context = LocalContext.current
                var taps by remember { mutableIntStateOf(0) }
                val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty() }
                // Seven taps start the self-test, as on the phone.
                Text(
                    "Speedwave $version", fontSize = 14.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().clickable(interactionSource = null, indication = null) {
                        if (++taps >= 7) {
                            taps = 0
                            onTest()
                        }
                    }.padding(vertical = 14.dp),
                )
            }
        }
    }
}

/** One setting. Numbers are turned with the crown, the rest is a short list. */
@Composable
fun SettingPage(setting: Setting, settings: Settings, onScrolled: (Boolean) -> Unit, onOpen: (Setting) -> Unit, onDone: () -> Unit) {
    val resources = LocalContext.current.resources
    val format = SpeedFormat(settings.unit)
    fun keep(key: String, value: Int) {
        Store.change(key, value.toString())
        onDone()
    }
    when (setting) {
        Setting.Limit -> WheelPage(S.string.limit, Settings.LIMIT_CHOICES, settings.limitMinutes, { limitText(resources, it) }, S.string.set) { keep(Settings.LIMIT, it) }
        Setting.Target -> WheelPage(S.string.sprint_target, Settings.SPRINT_CHOICES, settings.sprintTarget, { "$it ${settings.unit.label}" }, S.string.set) { keep(Settings.SPRINT, it) }
        Setting.DayEnd -> DayEndPage(settings, onDone)
        Setting.DayBattery -> WheelPage(S.string.day_battery_short, listOf(5, 10, 15, 20, 25, 30, 35, 40), settings.dayBattery, { "$it %" }, S.string.set) { keep(Settings.DAY_BATTERY, it) }
        Setting.Strength -> StrengthPage(settings)
        Setting.VoiceLevel -> VoiceLevelPage(settings)
        Setting.Quick -> WheelPage(S.string.quick_start, Settings.QUICK_CHOICES, settings.quickChoice, { quickText(resources, it) }, S.string.set) { keep(Settings.QUICK, it) }
        Setting.Warn -> WheelPage(S.string.warn, Settings.WARN_CHOICES, settings.warnKmh, { warnText(resources, format, it) }, S.string.set) { keep(Settings.WARN, it) }
        Setting.Still -> {
            // -1: do not ask at all.
            val choices = listOf(-1) + Settings.STILL_CHOICES
            val off = stringResource(S.string.off)
            WheelPage(S.string.still_after, choices, if (settings.autoStop) settings.stillMinutes ?: 0 else -1, { if (it < 0) off else stillText(resources, it) }, S.string.set) {
                Store.change(Settings.AUTO_STOP, if (it < 0) "0" else "1")
                if (it >= 0) Store.change(Settings.STILL, it.toString())
                onDone()
            }
        }
        else -> ListPage(setting, settings, onScrolled, onOpen)
    }
}

@Composable
private fun ListPage(setting: Setting, settings: Settings, onScrolled: (Boolean) -> Unit, onOpen: (Setting) -> Unit) {
    val list = rememberScalingLazyListState(initialCenterItemIndex = 0)
    Scrolled(list, onScrolled)
    ScreenScaffold(scrollState = list) { padding ->
        ScalingLazyColumn(state = list, autoCentering = null, contentPadding = padding, modifier = Modifier.fillMaxSize()) {
            when (setting) {
                Setting.Profile -> {
                    heading(S.string.profile)
                    choices(Profile.entries, { it == settings.profile }, { stringResource(it.label) }) {
                        Store.change(Settings.PROFILE, it.id)
                        Store.change(Settings.MODE, it.mode.id)
                    }
                }
                Setting.Mode -> {
                    heading(S.string.mode)
                    choices(Mode.entries, { it == settings.mode }, { stringResource(it.label) }) { Store.change(Settings.MODE, it.id) }
                    item { Text(stringResource(settings.mode.text), fontSize = 14.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) }
                }
                Setting.Voice -> {
                    heading(S.string.voice)
                    row(S.string.voice, { stringResource(settings.voice.label) }) { onOpen(Setting.VoiceLevel) }
                    heading(S.string.voice_where)
                    choices(VoiceWhere.entries, { it == settings.voiceWhere }, { stringResource(it.label) }) { Store.change(Settings.VOICE_WHERE, it.id) }
                    toggle(S.string.voice_aloud, settings.voiceAloud, Settings.VOICE_ALOUD)
                }
                Setting.Lock -> {
                    heading(S.string.lock_heading)
                    toggle(S.string.lock_watch, settings.lockAtStart(Source.Watch), Settings.lockKey(Source.Watch))
                    toggle(S.string.lock_phone, settings.lockAtStart(Source.Phone), Settings.lockKey(Source.Phone))
                    item { Text(stringResource(S.string.lock_watch_text), fontSize = 14.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) }
                }
                Setting.Unit -> {
                    heading(S.string.unit)
                    choices(SpeedUnit.entries, { it == settings.unit }, { it.label }) { Store.change(Settings.UNIT, it.id) }
                }
                Setting.Dial -> {
                    heading(S.string.dial)
                    choices(DialStyle.entries, { it == settings.dial }, { stringResource(it.label) }) { Store.change(Settings.DIAL, it.id) }
                    toggle(S.string.decimal, settings.decimal, Settings.DECIMAL)
                    toggle(S.string.dial_fill, settings.dialFill, Settings.DIAL_FILL)
                    toggle(S.string.dial_rim, settings.dialRim, Settings.DIAL_RIM)
                }
                Setting.Vibration -> {
                    heading(S.string.vibration)
                    row(S.string.buzz_strength, { stringResource(settings.buzzLevel.label) }) { onOpen(Setting.Strength) }
                    toggle(S.string.buzz_best, settings.buzzMax, Settings.BUZZ_MAX)
                    toggle(S.string.buzz_record, settings.buzzRecord, Settings.BUZZ_RECORD)
                    choices(BuzzWhere.entries, { it == settings.buzzWhere }, { stringResource(it.label) }) { Store.change(Settings.BUZZ_WHERE, it.id) }
                }
                Setting.AlwaysBig -> {
                    heading(S.string.always_big)
                    choices(
                        listOf(Metric.Max, Metric.AverageMoving, Metric.AverageTotal, Metric.Distance, Metric.Descent, Metric.Duration, Metric.Speed),
                        { it == settings.ambient }, { stringResource(it.label) },
                    ) { Store.change(Settings.AMBIENT, it.id) }
                }
                Setting.AlwaysSmall -> {
                    heading(S.string.always_small)
                    items(listOf(Metric.Duration, Metric.Distance, Metric.AverageMoving, Metric.Max, Metric.Descent, Metric.Battery)) { metric ->
                        val small = settings.ambientSmall
                        SwitchButton(
                            checked = metric in small,
                            onCheckedChange = {
                                // Two at most: more would not be readable.
                                val next = if (metric in small) small - metric else (small.toList().takeLast(1) + metric).toSet()
                                Store.change(Settings.AMBIENT_SMALL, next.joinToString(",") { it.id })
                            },
                            modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(metric.label)) },
                        )
                    }
                }
                Setting.Devices -> {
                    heading(S.string.devices)
                    toggle(S.string.measure_both, settings.measureBoth, Settings.BOTH)
                    toggle(S.string.screen_on, settings.keepScreenOn, Settings.SCREEN_ON)
                    toggle(S.string.ask_duration, settings.askDuration, Settings.ASK_DURATION)
                }
                else -> Unit
            }
        }
    }
}

/**
 * A number to turn with the crown or a finger, in the middle of a ring that fills with it. The
 * button takes it over; swiping back leaves everything as it was.
 */
@Composable
fun <T> WheelPage(title: Int, choices: List<T>, chosen: T, label: (T) -> String, button: Int, onPick: (T) -> Unit) {
    val state = rememberPickerState(choices.size, if (chosen in choices) choices.indexOf(chosen) else if (chosen is Int) nearest(choices.filterIsInstance<Int>(), chosen) else 0, shouldRepeatOptions = false)
    ScreenScaffold { _ ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val h = maxHeight
            val density = LocalDensity.current
            Ring(state.selectedOptionIndex / (choices.size - 1f).coerceAtLeast(1f))
            Text(
                stringResource(title), fontSize = with(density) { (h * 0.066f).toSp() }, textAlign = TextAlign.Center, maxLines = 1,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.TopCenter).padding(top = h * 0.16f).fillMaxWidth(0.66f),
            )
            Picker(
                state = state,
                contentDescription = { label(choices[state.selectedOptionIndex]) },
                modifier = Modifier.align(Alignment.TopCenter).padding(top = h * 0.24f).fillMaxWidth(0.72f).height(h * 0.48f),
            ) { index ->
                val here = index == selectedOptionIndex
                Box(Modifier.fillMaxWidth().height(h * 0.17f), contentAlignment = Alignment.Center) {
                    Text(
                        label(choices[index]), maxLines = 1, softWrap = false, textAlign = TextAlign.Center,
                        // Words take more room than numbers.
                        fontSize = with(density) { (h * if (!here) 0.085f else if (label(choices[index]).length > 9) 0.1f else 0.145f).toSp() },
                        fontWeight = if (here) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (here) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            EdgeButton(
                onClick = { onPick(choices[state.selectedOptionIndex]) }, buttonSize = footSize(h),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) { Text(stringResource(button), fontSize = textSize(h * 0.07f), fontWeight = FontWeight.SemiBold, maxLines = 1) }
        }
    }
}

private fun ScalingLazyListScope.row(title: Int, value: @Composable () -> String?, onClick: () -> Unit) = item {
    val text = value()
    Button(
        onClick = onClick, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.filledTonalButtonColors(),
        secondaryLabel = if (text == null) null else { { Text(text, maxLines = 1) } },
        label = { Text(stringResource(title), maxLines = 1) },
    )
}

private fun ScalingLazyListScope.heading(text: Int) = item { ListHeader { Text(stringResource(text), textAlign = TextAlign.Center) } }

private fun <T> ScalingLazyListScope.choices(all: List<T>, chosen: (T) -> Boolean, label: @Composable (T) -> String, onPick: (T) -> Unit) =
    items(all) { item ->
        RadioButton(selected = chosen(item), onSelect = { onPick(item) }, modifier = Modifier.fillMaxWidth(), label = { Text(label(item)) })
    }

private fun ScalingLazyListScope.toggle(text: Int, on: Boolean, key: String) = item {
    SwitchButton(checked = on, onCheckedChange = { Store.change(key, if (it) "1" else "0") }, modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(text)) })
}
