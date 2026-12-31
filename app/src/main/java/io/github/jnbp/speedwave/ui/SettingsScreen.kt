package io.github.jnbp.speedwave.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jnbp.speedwave.R
import io.github.jnbp.speedwave.core.DialStyle
import io.github.jnbp.speedwave.core.Metric
import io.github.jnbp.speedwave.core.Mode
import io.github.jnbp.speedwave.core.Profile
import io.github.jnbp.speedwave.core.Settings
import io.github.jnbp.speedwave.core.Source
import io.github.jnbp.speedwave.core.SpeedFormat
import io.github.jnbp.speedwave.core.SpeedUnit
import io.github.jnbp.speedwave.shared.DeviceNotes
import io.github.jnbp.speedwave.shared.OtherDevice
import io.github.jnbp.speedwave.shared.Store
import io.github.jnbp.speedwave.shared.dayEndText
import io.github.jnbp.speedwave.shared.label
import io.github.jnbp.speedwave.shared.limitText
import io.github.jnbp.speedwave.shared.quickText
import io.github.jnbp.speedwave.shared.stillText
import io.github.jnbp.speedwave.shared.text
import io.github.jnbp.speedwave.shared.warnText
import io.github.jnbp.speedwave.shared.R as S

private const val SOURCE = "https://github.com/jnbp/speedwave"

/** The lines whose choices come up from below. */
private enum class Sheet { Sport, Mode, Duration, Quick, Warn, Lock, Stop, Unit, Dial, AlwaysOn, Backup }

/** Everything that can be set, in the order of a ride, with what is chosen now. */
@Composable
fun SettingsScreen(settings: Settings, onTest: () -> Unit, onLicenses: () -> Unit, onIntro: () -> Unit, onVibration: () -> Unit, onVoice: () -> Unit, onDay: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val resources = context.resources
    var open by rememberSaveable { mutableStateOf<Sheet?>(null) }
    val off = stringResource(S.string.off)
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        PageHead(stringResource(S.string.settings), onBack = onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 24.dp)) {
            Hint(R.string.synced, Modifier.padding(start = 4.dp))
            RowGroup(
                R.string.group_before,
                listOf(
                    SettingRow(R.drawable.ic_sport, S.string.profile, stringResource(settings.profile.label)) { open = Sheet.Sport },
                    SettingRow(
                        R.drawable.ic_mode, S.string.mode,
                        stringResource(settings.mode.label) + if (settings.mode == Mode.Sprint) " 0–${settings.sprintTarget}" else "",
                    ) { open = Sheet.Mode },
                    SettingRow(R.drawable.ic_time, S.string.duration_setting, limitText(resources, settings.limitMinutes)) { open = Sheet.Duration },
                    SettingRow(R.drawable.ic_sun, S.string.whole_day, dayEndText(context, settings.dayEnd), onClick = onDay),
                    SettingRow(R.drawable.ic_tile, R.string.row_quick, quickText(resources, settings.quickChoice)) { open = Sheet.Quick },
                ),
            )
            val phone = settings.lockAtStart(Source.Phone)
            val watch = settings.lockAtStart(Source.Watch)
            RowGroup(
                R.string.group_during,
                listOf(
                    SettingRow(R.drawable.ic_vibration, S.string.vibration, if (settings.buzzMax || settings.buzzRecord) "${stringResource(settings.buzzLevel.label)}, ${stringResource(settings.buzzWhere.label)}" else off, onClick = onVibration),
                    SettingRow(R.drawable.ic_voice, S.string.voice, stringResource(settings.voice.label), onClick = onVoice),
                    SettingRow(R.drawable.ic_warn, R.string.row_warn, warnText(resources, SpeedFormat(settings.unit), settings.warnKmh)) { open = Sheet.Warn },
                    SettingRow(
                        S.drawable.ic_lock, R.string.row_lock,
                        if (phone && watch) stringResource(S.string.both) else if (phone) stringResource(S.string.phone) else if (watch) stringResource(S.string.watch) else off,
                    ) { open = Sheet.Lock },
                    SettingRow(R.drawable.ic_stop_row, R.string.row_stop, if (settings.autoStop) stillText(resources, settings.stillMinutes ?: 0) else off) { open = Sheet.Stop },
                ),
            )
            RowGroup(
                R.string.group_display,
                listOf(
                    SettingRow(R.drawable.ic_unit, S.string.unit, settings.unit.label) { open = Sheet.Unit },
                    SettingRow(R.drawable.ic_dial, S.string.dial, stringResource(settings.dial.label)) { open = Sheet.Dial },
                    SettingRow(R.drawable.ic_decimal, R.string.row_decimal, on = settings.decimal, text = R.string.row_decimal_text) { Store.change(Settings.DECIMAL, if (settings.decimal) "0" else "1") },
                    SettingRow(R.drawable.ic_screen, R.string.row_screen, on = settings.keepScreenOn, text = R.string.row_screen_text) { Store.change(Settings.SCREEN_ON, if (settings.keepScreenOn) "0" else "1") },
                    SettingRow(R.drawable.ic_watch, R.string.row_always, stringResource(settings.ambient.label)) { open = Sheet.AlwaysOn },
                ),
            )
            val saved = remember { DeviceNotes.lastBackup(context) }
            val offer by OtherDevice.offer.collectAsStateWithLifecycle()
            RowGroup(
                S.string.devices,
                listOfNotNull(
                    SettingRow(R.drawable.ic_both, R.string.row_both, on = settings.measureBoth, text = S.string.measure_both_text) { Store.change(Settings.BOTH, if (settings.measureBoth) "0" else "1") },
                    SettingRow(R.drawable.ic_backup, S.string.backup, saved) { open = Sheet.Backup },
                    if (offer == OtherDevice.Offer.None) null else SettingRow(
                        R.drawable.ic_watch,
                        when (offer) {
                            OtherDevice.Offer.Opened -> S.string.look_watch
                            OtherDevice.Offer.Failed -> S.string.offer_failed
                            else -> S.string.get_on_watch
                        },
                    ) { OtherDevice.open(context) },
                ),
            )
            About(onTest, onLicenses, onIntro)
            open?.let { SheetFor(it, settings, saved) { open = null } }
        }
    }
}

@Composable
private fun SheetFor(sheet: Sheet, settings: Settings, saved: String?, onClose: () -> Unit) {
    val context = LocalContext.current
    val resources = context.resources
    when (sheet) {
        Sheet.Sport -> ChoiceSheet(S.string.profile, onClose) {
            Choices(Profile.entries, { it == settings.profile }, { stringResource(it.label) }) {
                Store.change(Settings.PROFILE, it.id)
                // The sport proposes what to count.
                Store.change(Settings.MODE, it.mode.id)
            }
        }
        Sheet.Mode -> ChoiceSheet(S.string.mode, onClose) {
            Choices(Mode.entries, { it == settings.mode }, { stringResource(it.label) }) { Store.change(Settings.MODE, it.id) }
            Hint(settings.mode.text)
            if (settings.mode == Mode.Sprint) {
                Label(S.string.sprint_target)
                Choices(Settings.SPRINT_CHOICES, { it == settings.sprintTarget }, { "$it ${settings.unit.label}" }) { Store.change(Settings.SPRINT, it.toString()) }
            }
        }
        Sheet.Duration -> ChoiceSheet(S.string.limit, onClose) {
            Choices(Settings.LIMIT_CHOICES, { it == settings.limitMinutes }, { limitText(resources, it) }) { Store.change(Settings.LIMIT, it.toString()) }
            Hint(S.string.limit_text)
            Toggle(S.string.ask_duration, S.string.ask_duration_text, settings.askDuration, Settings.ASK_DURATION)
        }
        Sheet.Quick -> ChoiceSheet(R.string.row_quick, onClose) {
            Hint(R.string.row_quick_text)
            Choices(Settings.QUICK_CHOICES, { it == settings.quickChoice }, { quickText(resources, it) }) { Store.change(Settings.QUICK, it.toString()) }
        }
        Sheet.Warn -> ChoiceSheet(R.string.row_warn, onClose) {
            Hint(R.string.row_warn_text)
            Choices(Settings.WARN_CHOICES, { it == settings.warnKmh }, { warnText(resources, SpeedFormat(settings.unit), it) }) { Store.change(Settings.WARN, it.toString()) }
        }
        Sheet.Lock -> ChoiceSheet(S.string.lock_heading, onClose) {
            Toggle(S.string.lock_phone, S.string.lock_at_start_text, settings.lockAtStart(Source.Phone), Settings.lockKey(Source.Phone))
            Toggle(S.string.lock_watch, S.string.lock_watch_text, settings.lockAtStart(Source.Watch), Settings.lockKey(Source.Watch))
        }
        Sheet.Stop -> ChoiceSheet(R.string.row_stop, onClose) {
            Toggle(S.string.auto_stop, S.string.auto_stop_text, settings.autoStop, Settings.AUTO_STOP)
            if (settings.autoStop) {
                Label(S.string.still_after)
                Choices(Settings.STILL_CHOICES, { it == (settings.stillMinutes ?: 0) }, { stillText(resources, it) }) { Store.change(Settings.STILL, it.toString()) }
            }
        }
        Sheet.Unit -> ChoiceSheet(S.string.unit, onClose) {
            Choices(SpeedUnit.entries, { it == settings.unit }, { it.label }) { Store.change(Settings.UNIT, it.id) }
        }
        Sheet.Dial -> ChoiceSheet(S.string.dial, onClose) {
            Choices(DialStyle.entries, { it == settings.dial }, { stringResource(it.label) }) { Store.change(Settings.DIAL, it.id) }
            Toggle(S.string.dial_fill, null, settings.dialFill, Settings.DIAL_FILL)
            Toggle(S.string.dial_rim, S.string.dial_rim_text, settings.dialRim, Settings.DIAL_RIM)
        }
        Sheet.AlwaysOn -> ChoiceSheet(R.string.row_always, onClose) {
            Label(S.string.big_value)
            Choices(
                listOf(Metric.Max, Metric.AverageMoving, Metric.AverageTotal, Metric.Distance, Metric.Descent, Metric.Duration, Metric.Speed),
                { it == settings.ambient }, { stringResource(it.label) },
            ) { Store.change(Settings.AMBIENT, it.id) }
            if (settings.ambient == Metric.Speed) Hint(S.string.live_speed_text)
            Label(S.string.small_values)
            val small = settings.ambientSmall
            Choices(
                listOf(Metric.Duration, Metric.Distance, Metric.AverageMoving, Metric.Max, Metric.Descent, Metric.Battery),
                { it in small }, { stringResource(it.label) },
            ) { metric ->
                // Two at most: more would not be readable.
                val next = if (metric in small) small - metric else (small.toList().takeLast(1) + metric).toSet()
                Store.change(Settings.AMBIENT_SMALL, next.joinToString(",") { it.id })
            }
        }
        Sheet.Backup -> ChoiceSheet(S.string.backup, onClose) {
            Text(
                if (saved != null) stringResource(S.string.backup_last, saved) else stringResource(S.string.backup_never),
                fontSize = 17.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 2.dp),
            )
            Hint(if (saved != null) R.string.backup_text else R.string.backup_check)
            FilledTonalButton(onClick = { DeviceNotes.openBackupSettings(context) }, modifier = Modifier.height(52.dp)) { Text(stringResource(R.string.backup_open), fontSize = 16.sp) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun About(onTest: () -> Unit, onLicenses: () -> Unit, onIntro: () -> Unit) {
    val context = LocalContext.current
    val links = LocalUriHandler.current
    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty() }
    var taps by remember { mutableIntStateOf(0) }
    Text(
        stringResource(R.string.about_text, version),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        // Seven taps start the self-test.
        modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 26.dp, bottom = 4.dp).clickable(interactionSource = null, indication = null) {
            if (++taps >= 7) {
                taps = 0
                onTest()
            }
        },
    )
    val privacy = stringResource(R.string.privacy_url)
    FlowRow {
        TextButton(onClick = onIntro) { Text(stringResource(R.string.intro_again), fontSize = 16.sp) }
        TextButton(onClick = { runCatching { links.openUri(privacy) } }) { Text(stringResource(R.string.privacy), fontSize = 16.sp) }
        TextButton(onClick = onLicenses) { Text(stringResource(R.string.licenses), fontSize = 16.sp) }
        TextButton(onClick = { runCatching { links.openUri(SOURCE) } }) { Text(stringResource(R.string.source_code), fontSize = 16.sp) }
    }
}
