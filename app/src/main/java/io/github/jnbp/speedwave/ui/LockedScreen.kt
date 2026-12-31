package io.github.jnbp.speedwave.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jnbp.speedwave.shared.Buzz
import io.github.jnbp.speedwave.shared.TouchLock
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import io.github.jnbp.speedwave.shared.R as S

private const val HOLD_MS = 1_000

/**
 * Lies over the live screen and takes every touch, so that a sleeve or the rain does nothing. The
 * lock has to be held for a second; meanwhile a ring closes round it.
 */
@Composable
fun LockedScreen(modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val shake = remember { Animatable(0f) }
    val ring = remember { Animatable(0f) }
    var hint by remember { mutableIntStateOf(0) }
    fun refuse() {
        hint++
        scope.launch {
            shake.snapTo(1f)
            shake.animateTo(0f, spring(dampingRatio = 0.18f, stiffness = 900f))
        }
    }
    BackHandler { refuse() }
    var told by remember { mutableStateOf(true) }
    LaunchedEffect(hint) {
        told = true
        delay(3_500)
        told = false
    }
    val said = stringResource(S.string.locked)
    val how = stringResource(S.string.hold_to_unlock)
    Box(modifier.fillMaxSize().pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown().consume()
            refuse()
            do {
                val event = awaitPointerEvent()
                event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
        }
    }) {
        Row(
            Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(end = 10.dp).offset { IntOffset((shake.value * 10.dp.toPx()).roundToInt(), 0) },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AnimatedVisibility(told, enter = fadeIn() + slideInHorizontally { it / 3 }, exit = fadeOut()) {
                Text(
                    how, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.inverseOnSurface,
                    modifier = Modifier.background(MaterialTheme.colorScheme.inverseSurface, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 9.dp),
                )
            }
            val mark = MaterialTheme.colorScheme.tertiary
            Box(
                Modifier.size(64.dp)
                    .semantics {
                        contentDescription = "$said. $how"
                        role = Role.Button
                        // For those who use the screen without seeing it.
                        onClick { TouchLock.unlock(); true }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(onPress = {
                            hint++
                            val filling = scope.launch {
                                ring.animateTo(1f, tween(HOLD_MS, easing = LinearEasing))
                                Buzz.click()
                                TouchLock.unlock()
                            }
                            tryAwaitRelease()
                            filling.cancel()
                            scope.launch { ring.animateTo(0f, tween(180)) }
                        })
                    }
                    .background(MaterialTheme.colorScheme.tertiaryContainer, CircleShape)
                    .drawBehind {
                        val width = 5.dp.toPx()
                        drawArc(
                            mark, -90f, 360f * ring.value, false, Offset(width / 2, width / 2), Size(size.width - width, size.height - width),
                            style = Stroke(width, cap = StrokeCap.Round),
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(S.drawable.ic_lock), null, Modifier.size(28.dp).graphicsLayer {
                        scaleX = 1f + ring.value * 0.15f
                        scaleY = scaleX
                    }, tint = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
        }
    }
}
