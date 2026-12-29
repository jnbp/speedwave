package io.github.jnbp.speedwave.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jnbp.speedwave.R
import io.github.jnbp.speedwave.core.Settings
import io.github.jnbp.speedwave.core.SpeedFormat
import io.github.jnbp.speedwave.shared.Entry
import io.github.jnbp.speedwave.shared.MiniChart
import io.github.jnbp.speedwave.shared.Store
import io.github.jnbp.speedwave.shared.label
import io.github.jnbp.speedwave.shared.numberStyle
import java.time.Instant
import java.time.Month
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale
import io.github.jnbp.speedwave.shared.R as S

private fun Entry.day(): ZonedDateTime = Instant.ofEpochMilli(startMs).atZone(ZoneId.systemDefault())

/** All rides of a year put together, with the best of every activity. */
@Composable
fun ReviewScreen(settings: Settings, onBack: () -> Unit) {
    val history by Store.history.collectAsStateWithLifecycle()
    val format = SpeedFormat(settings.unit)
    val ground = LocalGround.current
    val all = history.orEmpty()
    val years = remember(all) { all.map { it.day().year }.distinct().sortedDescending() }
    // 0: all of them.
    var chosen by rememberSaveable { mutableStateOf(years.firstOrNull() ?: 0) }
    val rides = remember(all, chosen) { all.filter { chosen == 0 || it.day().year == chosen } }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.padding(start = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back)) }
            Text(stringResource(R.string.review), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (years + 0).forEach { year ->
                FilterChip(
                    selected = year == chosen, onClick = { chosen = year }, modifier = Modifier.height(44.dp),
                    label = { Text(if (year == 0) stringResource(R.string.all_years) else year.toString(), fontSize = 16.sp) },
                    shape = RoundedCornerShape(if (year == chosen) 22.dp else 14.dp),
                )
            }
        }
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Row(Modifier.padding(start = 24.dp), verticalAlignment = Alignment.Bottom) {
                Text(format.distance(rides.sumOf { it.distance }), style = numberStyle(64.sp), maxLines = 1)
            }
            Text(stringResource(R.string.per_month), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 24.dp, bottom = 12.dp))
            val months = remember(rides) { FloatArray(12).also { sums -> rides.forEach { sums[it.day().monthValue - 1] += it.distance.toFloat() } } }
            // A month is a point of the hill; at the ends it comes down to the ground.
            key(chosen) { MiniChart(listOf(0f) + months.toList() + 0f, ground.color, Modifier.fillMaxWidth().height(150.dp)) }
            Column(Modifier.fillMaxWidth().background(ground.color).padding(horizontal = 24.dp).navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Month.entries.forEach {
                        Text(it.getDisplayName(TextStyle.NARROW, Locale.getDefault()), color = ground.on, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    }
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Value(stringResource(R.string.rides), rides.size.toString())
                    Value(stringResource(S.string.duration), SpeedFormat.minutes(rides.sumOf { it.movingMs }))
                    Value(stringResource(S.string.descent), format.height(rides.sumOf { it.descent.toDouble() }.toFloat()))
                }
                Value(stringResource(R.string.longest), format.distance(rides.maxOfOrNull { it.distance } ?: 0.0))
                Text(stringResource(R.string.per_activity), color = ground.on, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 24.dp, bottom = 8.dp))
                rides.groupBy { it.profile }.mapNotNull { (_, of) -> of.maxByOrNull { it.max }?.let { it to of.size } }.sortedByDescending { it.second }.forEach { (best, count) ->
                    HorizontalDivider(color = ground.line)
                    Row(Modifier.fillMaxWidth().height(60.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(best.profile.label), color = ground.on, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                            Text("${stringResource(R.string.rides)}: $count", color = ground.on, fontSize = 14.sp)
                        }
                        MiniChart(best.shape, ground.key, Modifier.size(84.dp, 36.dp))
                        Text(format.fine(best.max), color = ground.on, style = numberStyle(24.sp))
                    }
                }
            }
        }
    }
}
