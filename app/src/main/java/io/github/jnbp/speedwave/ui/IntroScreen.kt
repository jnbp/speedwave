package io.github.jnbp.speedwave.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jnbp.speedwave.R
import io.github.jnbp.speedwave.core.Settings
import io.github.jnbp.speedwave.shared.Dial
import io.github.jnbp.speedwave.shared.OtherDevice
import io.github.jnbp.speedwave.shared.Recorder
import io.github.jnbp.speedwave.shared.numberStyle
import io.github.jnbp.speedwave.shared.roundPlace
import kotlinx.coroutines.launch
import kotlin.math.sin
import io.github.jnbp.speedwave.shared.R as S

private const val PAGES = 3

/** Three pages at the first start: what it is, the two permissions, watch and backup. */
@Composable
fun IntroScreen(settings: Settings, onDone: () -> Unit) {
    val context = LocalContext.current
    val ground = LocalGround.current
    val pager = rememberPagerState { PAGES }
    val scope = rememberCoroutineScope()
    fun go(page: Int) {
        scope.launch { pager.animateScrollToPage(page) }
    }
    fun finish() {
        // Whoever saw the offer for the watch here does not need it again on the start page.
        if (pager.currentPage == PAGES - 1 && OtherDevice.offer.value != OtherDevice.Offer.None) OtherDevice.decline(context)
        onDone()
    }
    // Whatever the answer is: the start button asks again when it has to.
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { go(2) }
    BackHandler(enabled = pager.currentPage > 0) { go(pager.currentPage - 1) }

    Column(Modifier.fillMaxSize()) {
        HorizontalPager(pager, Modifier.weight(1f).statusBarsPadding(), verticalAlignment = Alignment.Top) { page ->
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val room = maxHeight
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    when (page) {
                        0 -> {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                val size = minOf(room * 0.56f, 330.dp)
                                Dial(
                                    speed = 0f, max = 0f, style = settings.dial, fill = settings.dialFill, colors = LocalSpeedColors.current,
                                    numberSize = 17.sp, thickness = size * 0.0085f, modifier = Modifier.size(size), sweep = true, place = roundPlace(12.dp),
                                )
                                Column(Modifier.clearAndSetSemantics {}, horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("0", style = numberStyle(84.sp))
                                    Text(settings.unit.label, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                            Title(stringResource(S.string.intro_title), TextAlign.Center)
                            Text(
                                stringResource(R.string.intro_text), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                            )
                        }
                        1 -> {
                            Title(stringResource(R.string.intro_permissions))
                            Item(R.drawable.ic_place, stringResource(S.string.intro_location), stringResource(R.string.intro_location_text))
                            Item(R.drawable.ic_bell, stringResource(R.string.intro_notice), stringResource(R.string.intro_notice_text))
                        }
                        else -> {
                            Title(stringResource(R.string.intro_ready))
                            WatchItem()
                            Item(R.drawable.ic_backup, stringResource(S.string.backup), stringResource(R.string.intro_backup_text))
                        }
                    }
                }
            }
        }
        // One long hill behind all pages: it goes by while they are turned.
        Canvas(Modifier.fillMaxWidth().height(84.dp)) {
            val at = pager.currentPage + pager.currentPageOffsetFraction
            val path = Path().apply {
                moveTo(0f, size.height + 1f)
                for (step in 0..STEPS) {
                    val x = step / STEPS.toFloat()
                    lineTo(x * size.width, size.height * (1f - height(at + x)))
                }
                lineTo(size.width, size.height + 1f)
                close()
            }
            drawPath(path, ground.color)
        }
        Column(
            Modifier.fillMaxWidth().background(ground.color).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.padding(bottom = 26.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(PAGES) { page ->
                    val here = page == pager.currentPage
                    val wide by animateDpAsState(if (here) 26.dp else 10.dp, label = "dot")
                    Box(Modifier.size(width = wide, height = 10.dp).background(if (here) ground.key else ground.on.copy(alpha = 0.4f), CircleShape))
                }
            }
            val granted = Recorder.hasPermission(context)
            val asks = pager.currentPage == 1 && !granted
            Button(
                onClick = {
                    when {
                        asks -> permissions.launch(
                            listOfNotNull(
                                Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION,
                                Manifest.permission.POST_NOTIFICATIONS.takeIf { Build.VERSION.SDK_INT >= 33 },
                            ).toTypedArray(),
                        )
                        pager.currentPage < PAGES - 1 -> go(pager.currentPage + 1)
                        else -> finish()
                    }
                },
                modifier = Modifier.fillMaxWidth().height(72.dp), shape = RoundedCornerShape(36.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ground.key, contentColor = ground.onKey),
            ) {
                val label = if (asks) S.string.allow else if (pager.currentPage < PAGES - 1) S.string.next else S.string.lets_go
                Text(stringResource(label), fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            }
            // Always there, so that the button above stays where it is.
            Box(Modifier.height(56.dp), contentAlignment = Alignment.Center) {
                if (pager.currentPage == 0) TextButton(onClick = { finish() }) { Text(stringResource(R.string.skip), color = ground.on, fontSize = 17.sp) }
                if (asks) TextButton(onClick = { go(2) }) { Text(stringResource(R.string.later), color = ground.on, fontSize = 17.sp) }
            }
        }
    }
}

private const val STEPS = 80

/** The hill at [x], counted in pages: between 0 and 1. */
private fun height(x: Float): Float = 0.5f + 0.27f * sin(x * 7.1f + 0.4f) + 0.2f * sin(x * 12.3f + 2f)

@Composable
private fun Title(text: String, align: TextAlign = TextAlign.Start) = Text(
    text, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, textAlign = align,
    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp).semantics { heading() },
)

/** The watch as it is right now: none, with Speedwave, or still without. */
@Composable
private fun WatchItem() {
    val context = LocalContext.current
    val offer by OtherDevice.offer.collectAsStateWithLifecycle()
    val name by OtherDevice.name.collectAsStateWithLifecycle()
    val title = name?.let { stringResource(R.string.intro_watch_connected, it) } ?: stringResource(R.string.intro_watch)
    val text = when {
        name == null -> R.string.intro_watch_none
        offer == OtherDevice.Offer.Missing -> R.string.intro_watch_missing
        offer == OtherDevice.Offer.Opened -> S.string.look_watch
        offer == OtherDevice.Offer.Failed -> S.string.offer_failed
        else -> R.string.intro_watch_there
    }
    Item(R.drawable.ic_watch, title, stringResource(text)) {
        if (offer == OtherDevice.Offer.Missing) {
            Button(onClick = { OtherDevice.open(context) }, modifier = Modifier.padding(top = 10.dp).height(48.dp)) { Text(stringResource(S.string.get_on_watch), fontSize = 16.sp) }
        }
    }
}

/** A card with a sign, a line and what it means. */
@Composable
fun Item(icon: Int, title: String, text: String, modifier: Modifier = Modifier, line: String? = null, more: @Composable () -> Unit = {}) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(26.dp), modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(18.dp)) {
            Icon(painterResource(icon), null, Modifier.padding(top = 1.dp).size(28.dp), tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.padding(start = 14.dp)) {
                Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                line?.let { Text(it, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 3.dp)) }
                Text(text, fontSize = 15.sp, lineHeight = 21.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 3.dp))
                more()
            }
        }
    }
}
