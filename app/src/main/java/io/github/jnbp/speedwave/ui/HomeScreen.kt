package io.github.jnbp.speedwave.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jnbp.speedwave.R
import io.github.jnbp.speedwave.core.Profile
import io.github.jnbp.speedwave.core.Settings
import io.github.jnbp.speedwave.core.SpeedFormat
import io.github.jnbp.speedwave.shared.Entry
import io.github.jnbp.speedwave.shared.MiniChart
import io.github.jnbp.speedwave.shared.OtherDevice
import io.github.jnbp.speedwave.shared.Speedwave
import io.github.jnbp.speedwave.shared.Store
import io.github.jnbp.speedwave.shared.label
import io.github.jnbp.speedwave.shared.limitText
import io.github.jnbp.speedwave.shared.numberStyle
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import io.github.jnbp.speedwave.shared.R as S

@Composable
fun HomeScreen(settings: Settings, onStart: () -> Unit, onOpen: (String) -> Unit, onSettings: () -> Unit, onTest: () -> Unit, onReview: () -> Unit) {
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
            Box(Modifier.weight(1f).fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.history_empty), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            }
        } else {
            LazyColumn(
                Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(entries.orEmpty(), key = { it.id }) { EntryRow(it, format, Modifier.animateItem()) { onOpen(it.id) } }
            }
        }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp)),
        ) {
            Surface(color = ground.color, contentColor = ground.on) {
                Column(Modifier.navigationBarsPadding().padding(top = 14.dp, bottom = 16.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Box {
                            var choosing by remember { mutableStateOf(false) }
                            TextButton(onClick = { choosing = true }, modifier = Modifier.height(48.dp)) {
                                Text(stringResource(settings.profile.label), color = ground.on, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                                Icon(painterResource(R.drawable.ic_expand), null, Modifier.padding(start = 6.dp).size(20.dp), tint = ground.on)
                            }
                            DropdownMenu(choosing, onDismissRequest = { choosing = false }, shape = RoundedCornerShape(20.dp)) {
                                Profile.entries.forEach { profile ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(profile.label), fontSize = 17.sp,
                                                fontWeight = if (profile == settings.profile) FontWeight.Bold else FontWeight.Normal,
                                            )
                                        },
                                        onClick = {
                                            choosing = false
                                            Store.change(Settings.PROFILE, profile.id)
                                        },
                                    )
                                }
                            }
                        }
                        Box {
                            var choosing by remember { mutableStateOf(false) }
                            val resources = LocalContext.current.resources
                            TextButton(onClick = { choosing = true }, modifier = Modifier.height(48.dp)) {
                                Text(limitText(resources, settings.limitMinutes), color = ground.on, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                                Icon(painterResource(R.drawable.ic_expand), null, Modifier.padding(start = 6.dp).size(20.dp), tint = ground.on)
                            }
                            DropdownMenu(choosing, onDismissRequest = { choosing = false }, shape = RoundedCornerShape(20.dp)) {
                                Settings.LIMIT_CHOICES.forEach { minutes ->
                                    DropdownMenuItem(
                                        text = { Text(limitText(resources, minutes), fontSize = 17.sp, fontWeight = if (minutes == settings.limitMinutes) FontWeight.Bold else FontWeight.Normal) },
                                        onClick = {
                                            choosing = false
                                            Store.change(Settings.LIMIT, minutes.toString())
                                        },
                                    )
                                }
                            }
                        }
                    }
                    if (Speedwave.isDebug) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.Center) {
                            TextButton(onClick = onTest, modifier = Modifier.height(48.dp)) { Text(stringResource(S.string.test_start), color = ground.on, fontSize = 15.sp) }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    // Squeezes a little under the finger.
                    val touch = remember { MutableInteractionSource() }
                    val pressed by touch.collectIsPressedAsState()
                    val corner by animateDpAsState(if (pressed) 20.dp else 36.dp, spring(dampingRatio = 0.5f, stiffness = 600f), label = "corner")
                    Button(
                        onClick = onStart,
                        interactionSource = touch,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(96.dp),
                        shape = RoundedCornerShape(corner),
                        colors = ButtonDefaults.buttonColors(containerColor = ground.key, contentColor = ground.onKey),
                    ) { Text(stringResource(S.string.start), fontSize = 32.sp, fontWeight = FontWeight.SemiBold) }
                }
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
