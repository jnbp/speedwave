package io.github.jnbp.speedwave.ui

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

/** Runs through the pages one above the other: back leads to the one below, and that one shows while the finger pulls. */
@Composable
fun Pages(pages: List<String>, onBack: () -> Unit, content: @Composable (String) -> Unit) {
    val page = pages.last()
    val below = pages.getOrNull(pages.size - 2)
    val state = remember { SeekableTransitionState(page) }
    var pulling by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var edge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
    PredictiveBackHandler(enabled = below != null) { events ->
        progress = 0f
        try {
            events.collect {
                pulling = true
                edge = it.swipeEdge
                progress = it.progress
            }
            pulling = false
            onBack()
        } catch (e: CancellationException) {
            pulling = false
            throw e
        }
    }
    val transition = rememberTransition(state, label = "page")
    if (pulling && below != null) {
        LaunchedEffect(progress) { state.seekTo(progress, below) }
    } else {
        LaunchedEffect(page) {
            if (state.currentState != page) {
                state.animateTo(page)
            } else {
                // Let go before it was far enough: the page slides back to its place.
                val rest = (state.fraction * transition.totalDurationNanos / 1_000_000).toInt()
                animate(state.fraction, 0f, animationSpec = tween(rest)) { value, _ ->
                    launch {
                        if (value > 0f) state.seekTo(value)
                        if (value == 0f) state.snapTo(page)
                    }
                }
            }
        }
    }
    val depths = remember { HashMap<String, Int>() }
    pages.forEachIndexed { i, name -> depths[name] = i }
    // Every page keeps its place, scrolled as it was, for as long as it is below another.
    val holder = rememberSaveableStateHolder()
    val kept = remember { HashSet<String>() }
    LaunchedEffect(pages, state.currentState) {
        kept += pages
        kept.filter { it !in pages && it != state.currentState && it != state.targetState }.forEach {
            holder.removeState(it)
            kept -= it
        }
    }
    transition.AnimatedContent(
        transitionSpec = {
            val back = (depths[targetState] ?: 0) < (depths[initialState] ?: 0)
            if (back) {
                val side = if (edge == BackEventCompat.EDGE_RIGHT) -1 else 1
                ContentTransform(
                    targetContentEnter = fadeIn(tween(250), 0.6f) + scaleIn(tween(300), 0.94f),
                    initialContentExit = scaleOut(tween(300, easing = LinearOutSlowInEasing), 0.86f) +
                        slideOutHorizontally(tween(300, easing = LinearEasing)) { side * it / 5 } + fadeOut(tween(120, delayMillis = 180)),
                    // The page left goes on top, away from the one below it.
                    targetContentZIndex = -1f,
                )
            } else (fadeIn() + scaleIn(initialScale = 0.96f)) togetherWith fadeOut()
        },
    ) { shown ->
        val corner by this.transition.animateDp(label = "corner") { if (it == EnterExitState.PostExit) 40.dp else 0.dp }
        Surface(
            color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize(), shape = RoundedCornerShape(corner),
            shadowElevation = if (corner > 0.dp) 8.dp else 0.dp,
        ) { holder.SaveableStateProvider(shown) { content(shown) } }
    }
}
