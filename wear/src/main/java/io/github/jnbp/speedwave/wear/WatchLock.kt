package io.github.jnbp.speedwave.wear

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import io.github.jnbp.speedwave.shared.Buzz
import io.github.jnbp.speedwave.shared.TouchLock
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import io.github.jnbp.speedwave.shared.R as S

/** How far the crown has been turned towards unlocking: 0 to 1. */
@Stable
class LockRing(private val need: Float) {
    var filled by mutableFloatStateOf(0f)
    var turns by mutableIntStateOf(0)

    fun turn(pixels: Float) {
        filled = (filled + abs(pixels) / need).coerceAtMost(1f)
        turns++
        if (filled >= 1f) open()
    }

    fun open() {
        filled = 0f
        Buzz.click()
        TouchLock.unlock()
    }
}

@Composable
fun rememberLockRing(): LockRing {
    val need = with(LocalDensity.current) { 150.dp.toPx() }
    return remember { LockRing(need) }
}

/**
 * Lies over the live pages while they are locked: taps and swipes only shake the lock. Turning the
 * crown a little fills the ring and unlocks; where the crown does not turn, holding the lock does.
 */
@Composable
fun WatchLock(ring: LockRing) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val shake = remember { Animatable(0f) }
    val shown by animateFloatAsState(ring.filled, spring(stiffness = 700f), label = "ring")
    fun refuse() {
        scope.launch {
            shake.snapTo(1f)
            shake.animateTo(0f, spring(dampingRatio = 0.16f, stiffness = 900f))
        }
    }
    BackHandler { refuse() }
    LaunchedEffect(ring.turns) {
        // Turned by the sleeve now and then: it empties again.
        delay(900)
        ring.filled = 0f
    }
    val how = "${stringResource(S.string.locked)}. ${stringResource(S.string.turn_to_unlock)}"
    val mark = MaterialTheme.colorScheme.tertiary
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .semantics {
                contentDescription = how
                onClick { ring.open(); true }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    // The swipe that closes an app belongs to the system unless it is told so.
                    view.parent?.requestDisallowInterceptTouchEvent(true)
                    down.consume()
                    refuse()
                    val onLock = (down.position - Offset(size.width / 2f, size.height * 0.84f)).getDistance() < size.width * 0.2f
                    val filling = if (onLock) scope.launch {
                        while (ring.filled < 0.97f) {
                            delay(40)
                            ring.filled += 0.025f
                            ring.turns++
                        }
                        ring.open()
                    } else null
                    do {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                    filling?.cancel()
                }
            },
        contentAlignment = Alignment.BottomCenter,
    ) {
        val h = maxHeight
        if (shown > 0.01f) Canvas(Modifier.fillMaxSize()) {
            val unit = size.minDimension / 200
            for (i in 0..60) {
                val angle = Math.toRadians(-126.0 + 252.0 * i / 60)
                fun at(r: Float) = Offset(center.x + r * unit * sin(angle).toFloat(), center.y - r * unit * cos(angle).toFloat())
                drawLine(Color.Black, at(100f), at(82f), 5.5f * unit, StrokeCap.Round)
                drawLine(mark.copy(alpha = if (i / 60f <= shown) 1f else 0.25f), at(96f), at(85f), 3f * unit, StrokeCap.Round)
            }
        }
        Column(
            Modifier.padding(bottom = h * 0.05f).offset { IntOffset((shake.value * 7.dp.toPx()).roundToInt(), 0) },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(painterResource(S.drawable.ic_lock), null, Modifier.size(h * 0.12f), tint = mark)
            Text(stringResource(S.string.turn_to_unlock), fontSize = textSize(h * 0.056f), maxLines = 1)
        }
    }
}
