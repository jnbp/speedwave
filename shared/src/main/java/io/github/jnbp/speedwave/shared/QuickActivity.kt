package io.github.jnbp.speedwave.shared

import android.app.Activity
import android.os.Handler
import android.os.Looper

/**
 * Starts a measurement from a widget or a tile without opening the app. It shows nothing and is
 * gone at once; Android gives a service the location only if something of the app is in front.
 */
class QuickActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private var asked = false
    private var looks = 0

    override fun onResume() {
        super.onResume()
        if (asked) return
        asked = true
        Recorder.recover(this)
        when {
            Recorder.shown.value != null -> finish()
            Recorder.hasPermission(this) -> {
                Recorder.start(this, minutes = Store.settings.value.quickMinutes)
                leave()
            }
            // The first time the app itself explains and asks.
            else -> {
                startActivity(Speedwave.openApp(this, Speedwave.ACTION_START))
                finish()
            }
        }
    }

    /** Stays until the service has reached the foreground. */
    private fun leave() {
        if (RecordingService.alive || ++looks > 20) finish() else handler.postDelayed(::leave, 100)
    }
}
