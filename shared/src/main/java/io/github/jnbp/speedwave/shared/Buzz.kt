package io.github.jnbp.speedwave.shared

import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import io.github.jnbp.speedwave.core.LimitAlert
import io.github.jnbp.speedwave.core.PeakAlert
import io.github.jnbp.speedwave.core.Source

/** Felt, not looked at: a new maximum, and the speed warning. On the wrist; on the phone only when it rides alone. */
internal object Buzz {
    private var sessionId: String? = null
    private var peak = PeakAlert()
    private var limit = LimitAlert()

    @Synchronized
    fun update(id: String, speed: Float, max: Float) {
        if (id != sessionId) {
            sessionId = id
            peak = PeakAlert()
            limit = LimitAlert()
        }
        val settings = Store.settings.value
        val newMax = peak.update(speed, max)
        val tooFast = limit.update(speed, settings.warnKmh / 3.6f)
        if (Speedwave.device.source == Source.Phone && Link.connected.value) return
        if (tooFast) play(longArrayOf(0, 350, 120, 350, 120, 350), 255)
        else if (newMax && settings.buzzMax) play(longArrayOf(0, 90, 90, 160), 200)
    }

    private fun play(timings: LongArray, strength: Int) {
        val vibrator: Vibrator = Speedwave.app.getSystemService(VibratorManager::class.java)?.defaultVibrator ?: return
        if (!vibrator.hasVibrator()) return
        val strengths = IntArray(timings.size) { if (it % 2 == 1) strength else 0 }
        runCatching { vibrator.vibrate(VibrationEffect.createWaveform(timings, if (vibrator.hasAmplitudeControl()) strengths else IntArray(timings.size) { if (it % 2 == 1) 255 else 0 }, -1)) }
    }
}
