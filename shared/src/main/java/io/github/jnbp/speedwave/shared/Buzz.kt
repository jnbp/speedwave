package io.github.jnbp.speedwave.shared

import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import io.github.jnbp.speedwave.core.BuzzPattern
import io.github.jnbp.speedwave.core.BuzzPatterns
import io.github.jnbp.speedwave.core.BuzzWhere
import io.github.jnbp.speedwave.core.LimitAlert
import io.github.jnbp.speedwave.core.LiveState
import io.github.jnbp.speedwave.core.Peak
import io.github.jnbp.speedwave.core.RecordAlert
import io.github.jnbp.speedwave.core.Source

/** Felt, not looked at: a new maximum, a record, and the speed warning; on the device chosen, or on the one that is there. */
object Buzz {
    private var sessionId: String? = null
    private var peak = RecordAlert()
    private var limit = LimitAlert()

    @Synchronized
    internal fun update(state: LiveState) {
        if (state.sessionId != sessionId) {
            sessionId = state.sessionId
            peak = RecordAlert()
            limit = LimitAlert()
        }
        val settings = Store.settings.value
        val reached = peak.update(state.speed, state.max, Store.record(state.profile, state.sessionId))
        val tooFast = limit.update(state.speed, settings.warnKmh / 3.6f)
        if (!feltHere(settings.buzzWhere)) return
        when {
            tooFast -> play(BuzzPatterns.warning)
            reached == Peak.Record && settings.buzzRecord -> play(BuzzPatterns.of(settings.buzzLevel, true))
            // A record is also a maximum: felt as one when only that is wanted.
            reached != null && settings.buzzMax -> play(BuzzPatterns.of(settings.buzzLevel, false))
        }
    }

    /** The device not chosen stands in when the other one is out of reach. */
    private fun feltHere(where: BuzzWhere): Boolean = when (where) {
        BuzzWhere.Both -> true
        BuzzWhere.Watch -> Speedwave.device.source == Source.Watch || !otherIsThere()
        BuzzWhere.Phone -> Speedwave.device.source == Source.Phone || !otherIsThere()
    }

    /** In reach, and with Speedwave on it. */
    private fun otherIsThere() = Link.connected.value && OtherDevice.offer.value == OtherDevice.Offer.None

    /** Lets it be felt right away, for the settings and the introduction, too. */
    fun play(pattern: BuzzPattern) {
        val vibrator: Vibrator = Speedwave.app.getSystemService(VibratorManager::class.java)?.defaultVibrator ?: return
        if (!vibrator.hasVibrator()) return
        val strength = if (vibrator.hasAmplitudeControl()) pattern.strength else 255
        val strengths = IntArray(pattern.timings.size) { if (it % 2 == 1) strength else 0 }
        runCatching { vibrator.vibrate(VibrationEffect.createWaveform(pattern.timings, strengths, -1)) }
    }

    /** A click under the finger, for wheels and switches. */
    fun click() {
        val vibrator: Vibrator = Speedwave.app.getSystemService(VibratorManager::class.java)?.defaultVibrator ?: return
        runCatching { vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)) }
    }
}
