package io.github.jnbp.speedwave.wear

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import io.github.jnbp.speedwave.shared.Recorder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.launch
import io.github.jnbp.speedwave.shared.R as S

/** Three short pages at the first start: what it is, that the crown turns it, and the permission. */
@Composable
fun IntroPages(onDone: () -> Unit) {
    val context = LocalContext.current
    var page by rememberSaveable { mutableIntStateOf(0) }
    // Whatever the answer is: the start button asks again when it has to.
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onDone() }
    BackHandler(enabled = page > 0) { page-- }
    val time by rememberSeconds()
    var began by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(page) { began = time }
    // The crown already turns something here, so that it is no secret.
    var turned by remember { mutableFloatStateOf(0f) }
    val spin by animateFloatAsState(turned, spring(dampingRatio = 0.6f, stiffness = 200f), label = "spin")
    val colors = LocalSpeedColors.current
    OnCrown { turned += it / 6f }
    BoxWithConstraints(
        Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val h = maxHeight
        Canvas(Modifier.fillMaxSize()) {
            val unit = size.minDimension / 200
            val since = time - began
            val offset = if (page == 1) spin + sin(time * 1.6f) * 28f else 0f
            for (i in -30..30) {
                val degrees = i * 4f + (offset % 4f)
                val lit = when (page) {
                    0 -> (i + 30) / 60f < sin((since / 2.4f).coerceAtMost(1f) * PI.toFloat()).coerceAtLeast(0.03f)
                    1 -> abs(degrees) < 3f
                    else -> abs(i) % 10 == (time * 6f).toInt() % 10
                }
                if (page == 2 && abs(degrees) > 118f) continue
                val angle = Math.toRadians(degrees.toDouble())
                fun at(r: Float) = Offset(center.x + r * unit * sin(angle).toFloat(), center.y - r * unit * cos(angle).toFloat())
                drawLine(if (lit) (if (page == 1) colors.mark else colors.accent) else colors.dim, at(96f), at(if (lit) 80f else 86f), 2.8f * unit, StrokeCap.Round)
            }
        }
        AnimatedContent(page, transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.85f)) togetherWith fadeOut() }, label = "intro") { shown ->
            Column(Modifier.padding(top = h * 0.24f).fillMaxWidth(0.7f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    stringResource(listOf(S.string.intro_title, R.string.intro_crown, R.string.intro_place)[shown]), fontSize = textSize(h * 0.105f), lineHeight = textSize(h * 0.12f),
                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                )
                Text(
                    stringResource(listOf(R.string.intro_text, R.string.intro_crown_text, R.string.intro_location_text)[shown]), fontSize = textSize(h * 0.064f), lineHeight = textSize(h * 0.08f),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(top = h * 0.03f),
                )
            }
        }
        val asks = page == 2 && !Recorder.hasPermission(context)
        EdgeButton(
            onClick = {
                when {
                    page < 2 -> page++
                    asks -> permissions.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.POST_NOTIFICATIONS))
                    else -> onDone()
                }
            },
            buttonSize = EdgeButtonSize.Small, modifier = Modifier.align(Alignment.BottomCenter),
        ) { Text(stringResource(if (asks) S.string.allow else if (page < 2) S.string.next else S.string.lets_go)) }
    }
}
