package io.github.jnbp.speedwave.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jnbp.speedwave.R
import io.github.jnbp.speedwave.core.DialStyle
import io.github.jnbp.speedwave.core.Metric
import io.github.jnbp.speedwave.core.Profile
import io.github.jnbp.speedwave.core.Settings
import io.github.jnbp.speedwave.core.SpeedFormat
import io.github.jnbp.speedwave.core.SpeedUnit
import io.github.jnbp.speedwave.shared.DeviceNotes
import io.github.jnbp.speedwave.shared.OtherDevice
import io.github.jnbp.speedwave.shared.Store
import io.github.jnbp.speedwave.shared.label
import io.github.jnbp.speedwave.shared.limitText
import io.github.jnbp.speedwave.shared.quickText
import io.github.jnbp.speedwave.shared.stillText
import io.github.jnbp.speedwave.shared.warnText
import io.github.jnbp.speedwave.shared.R as S

private const val SOURCE = "https://github.com/jnbp/speedwave"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(settings: Settings, onTest: () -> Unit, onLicenses: () -> Unit, onIntro: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.padding(start = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back)) }
            Text(stringResource(S.string.settings), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        }
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.synced), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp))

            Heading(S.string.unit)
            Choices(SpeedUnit.entries, { it == settings.unit }, { it.label }) { Store.change(Settings.UNIT, it.id) }
            Heading(S.string.profile)
            Choices(Profile.entries, { it == settings.profile }, { stringResource(it.label) }) { Store.change(Settings.PROFILE, it.id) }
            Heading(S.string.dial)
            Choices(DialStyle.entries, { it == settings.dial }, { stringResource(it.label) }) { Store.change(Settings.DIAL, it.id) }
            Toggle(S.string.dial_fill, null, settings.dialFill, Settings.DIAL_FILL)
            Toggle(S.string.dial_rim, S.string.dial_rim_text, settings.dialRim, Settings.DIAL_RIM)

            Heading(S.string.always_on)
            Text(stringResource(S.string.big_value), modifier = Modifier.padding(start = 4.dp))
            Choices(
                listOf(Metric.Max, Metric.AverageMoving, Metric.AverageTotal, Metric.Distance, Metric.Descent, Metric.Duration, Metric.Speed),
                { it == settings.ambient }, { stringResource(it.label) },
            ) { Store.change(Settings.AMBIENT, it.id) }
            if (settings.ambient == Metric.Speed) Text(stringResource(S.string.live_speed_text), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp))
            Text(stringResource(S.string.small_values), modifier = Modifier.padding(start = 4.dp, top = 6.dp))
            val small = settings.ambientSmall
            Choices(
                listOf(Metric.Duration, Metric.Distance, Metric.AverageMoving, Metric.Max, Metric.Descent, Metric.Battery),
                { it in small }, { stringResource(it.label) },
            ) { metric ->
                // Two at most: more would not be readable.
                val next = if (metric in small) small - metric else (small.toList().takeLast(1) + metric).toSet()
                Store.change(Settings.AMBIENT_SMALL, next.joinToString(",") { it.id })
            }

            Heading(S.string.measuring)
            Toggle(S.string.screen_on, null, settings.keepScreenOn, Settings.SCREEN_ON)
            Toggle(S.string.auto_stop, S.string.auto_stop_text, settings.autoStop, Settings.AUTO_STOP)
            val resources = context.resources
            if (settings.autoStop) {
                Text(stringResource(S.string.still_after), modifier = Modifier.padding(start = 4.dp, top = 6.dp))
                Choices(Settings.STILL_CHOICES, { it == (settings.stillMinutes ?: 0) }, { stillText(resources, it) }) { Store.change(Settings.STILL, it.toString()) }
            }
            Text(stringResource(S.string.limit), modifier = Modifier.padding(start = 4.dp, top = 6.dp))
            Choices(Settings.LIMIT_CHOICES, { it == settings.limitMinutes }, { limitText(resources, it) }) { Store.change(Settings.LIMIT, it.toString()) }
            Text(stringResource(S.string.limit_text), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp))
            Text(stringResource(S.string.quick_start), modifier = Modifier.padding(start = 4.dp, top = 6.dp))
            Choices(Settings.QUICK_CHOICES, { it == settings.quickChoice }, { quickText(resources, it) }) { Store.change(Settings.QUICK, it.toString()) }
            Toggle(S.string.ask_duration, S.string.ask_duration_text, settings.askDuration, Settings.ASK_DURATION)

            Heading(S.string.vibration)
            Toggle(S.string.buzz_max, null, settings.buzzMax, Settings.BUZZ_MAX)
            Text(stringResource(S.string.warn), modifier = Modifier.padding(start = 4.dp, top = 6.dp))
            Choices(Settings.WARN_CHOICES, { it == settings.warnKmh }, { warnText(resources, SpeedFormat(settings.unit), it) }) { Store.change(Settings.WARN, it.toString()) }

            Heading(S.string.devices)
            Toggle(S.string.measure_both, S.string.measure_both_text, settings.measureBoth, Settings.BOTH)

            val saved = remember { DeviceNotes.lastBackup(context) }
            Item(
                R.drawable.ic_backup, stringResource(S.string.backup),
                stringResource(if (saved != null) R.string.backup_text else R.string.backup_check), Modifier.padding(top = 18.dp),
                line = if (saved != null) stringResource(S.string.backup_last, saved) else stringResource(S.string.backup_never),
            ) {
                TextButton(onClick = { DeviceNotes.openBackupSettings(context) }, contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.backup_open), fontSize = 16.sp) }
            }

            Heading(R.string.about)
            val version = versionOf(context)
            var taps by androidx.compose.runtime.remember { mutableIntStateOf(0) }
            Text(
                stringResource(R.string.about_text, version),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                // Seven taps start the self-test.
                modifier = Modifier.padding(horizontal = 4.dp).clickable(interactionSource = null, indication = null) {
                    if (++taps >= 7) {
                        taps = 0
                        onTest()
                    }
                },
            )
            val links = LocalUriHandler.current
            val offer by OtherDevice.offer.collectAsStateWithLifecycle()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (offer != OtherDevice.Offer.None) {
                    TextButton(onClick = { OtherDevice.open(context) }) {
                        Text(
                            stringResource(
                                when (offer) {
                                    OtherDevice.Offer.Opened -> S.string.look_watch
                                    OtherDevice.Offer.Failed -> S.string.offer_failed
                                    else -> S.string.get_on_watch
                                },
                            ),
                            fontSize = 16.sp,
                        )
                    }
                }
                TextButton(onClick = { runCatching { links.openUri(SOURCE) } }) { Text(stringResource(R.string.source_code), fontSize = 16.sp) }
                val privacy = stringResource(R.string.privacy_url)
                TextButton(onClick = { runCatching { links.openUri(privacy) } }) { Text(stringResource(R.string.privacy), fontSize = 16.sp) }
                TextButton(onClick = onLicenses) { Text(stringResource(R.string.licenses), fontSize = 16.sp) }
                TextButton(onClick = onIntro) { Text(stringResource(R.string.intro_again), fontSize = 16.sp) }
            }
        }
    }
}

@Composable
private fun versionOf(context: android.content.Context): String =
    androidx.compose.runtime.remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty() }

@Composable
private fun Heading(text: Int) = Text(
    stringResource(text), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
    modifier = Modifier.padding(start = 4.dp, top = 20.dp).semantics { heading() },
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Choices(all: List<T>, chosen: (T) -> Boolean, label: @Composable (T) -> String, onPick: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        all.forEach { item ->
            FilterChip(
                selected = chosen(item),
                onClick = { onPick(item) },
                label = { Text(label(item), fontSize = 16.sp) },
                modifier = Modifier.height(48.dp).padding(vertical = 2.dp),
                shape = RoundedCornerShape(if (chosen(item)) 22.dp else 14.dp),
            )
        }
    }
}

@Composable
private fun Toggle(title: Int, text: Int?, on: Boolean, key: String) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(22.dp)) {
        Row(
            Modifier.fillMaxWidth().toggleable(on, role = Role.Switch) { Store.change(key, if (it) "1" else "0") }.padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(title), fontSize = 17.sp, fontWeight = FontWeight.Medium)
                if (text != null) Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = on, onCheckedChange = null)
        }
    }
}
