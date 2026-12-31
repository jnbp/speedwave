package io.github.jnbp.speedwave.wear

import android.content.Context
import android.view.InputDevice
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.EdgeButtonSize

/**
 * Gives the turning of the crown to whoever asked for it last, before the focus of the screen is
 * even looked at: a tap somewhere can take that away, and then the crown would do nothing.
 */
object Crown {
    private val listeners = ArrayList<(Float) -> Unit>()

    /** Called by the activity for every event. True: taken. */
    fun take(context: Context, event: MotionEvent): Boolean {
        if (event.action != MotionEvent.ACTION_SCROLL || !event.isFromSource(InputDevice.SOURCE_ROTARY_ENCODER)) return false
        val listener = listeners.lastOrNull() ?: return false
        listener(-event.getAxisValue(MotionEvent.AXIS_SCROLL) * ViewConfiguration.get(context).scaledVerticalScrollFactor)
        return true
    }

    internal fun add(listener: (Float) -> Unit) {
        listeners += listener
    }

    internal fun remove(listener: (Float) -> Unit) {
        listeners -= listener
    }
}

/** Takes the turning of the crown while [active], in pixels, down being positive. */
@Composable
fun OnCrown(active: Boolean = true, onTurn: (Float) -> Unit) {
    val turned by rememberUpdatedState(onTurn)
    DisposableEffect(active) {
        val listener: (Float) -> Unit = { turned(it) }
        if (active) Crown.add(listener)
        onDispose { Crown.remove(listener) }
    }
}

/** So far the crown is turned for one step of a wheel. */
@Composable
fun crownStep(): Float = with(LocalDensity.current) { 52.dp.toPx() }

@Composable
fun textSize(height: Dp): TextUnit = with(LocalDensity.current) { height.toSp() }

/** The button at the foot keeps its height on every watch; a small one gets the lower kind, or it would cover what is above. */
@Composable
fun footSize(height: Dp): EdgeButtonSize = if (height < 212.dp) EdgeButtonSize.ExtraSmall else EdgeButtonSize.Small

/** Seconds going by, for what moves by itself on the screen. */
@Composable
fun rememberSeconds(running: Boolean = true): State<Float> = produceState(0f, running) {
    if (!running) return@produceState
    val begin = withFrameMillis { it }
    while (true) withFrameMillis { value = (it - begin) / 1000f }
}
