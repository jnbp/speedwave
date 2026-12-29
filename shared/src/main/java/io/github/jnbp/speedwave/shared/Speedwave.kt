package io.github.jnbp.speedwave.shared

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.util.Log
import androidx.core.app.NotificationCompat
import io.github.jnbp.speedwave.core.LiveState
import io.github.jnbp.speedwave.core.Source
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

internal const val TAG = "Speedwave"

/** What differs between the phone and the watch app; set once when the process starts. */
class Device(
    val source: Source,
    val activity: Class<out Activity>,
    /** Adds what only one of the two has to the notification of a measurement (the ongoing activity of the watch). */
    val decorate: (Context, NotificationCompat.Builder, LiveState?) -> Unit = { _, _, _ -> },
    /** Widgets, tiles and complications: the state worth showing there changed. */
    val surfaces: (Context) -> Unit = {},
)

/** To start measuring; with [join] as part of that measurement of the other device. */
class Wish(val join: String?)

object Speedwave {
    lateinit var app: Context
        private set
    lateinit var device: Device
        private set

    val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, e -> Log.w(TAG, "background work failed", e) },
    )

    /** Started from Android Studio: the self-test has a button of its own then. */
    val isDebug: Boolean get() = app.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    fun init(context: Context, device: Device) {
        app = context.applicationContext
        this.device = device
        Store.open(app)
    }

    /** [join]: the measurement of the other device to take part in, with [ACTION_JOIN]. */
    fun openApp(context: Context, action: String? = null, join: String? = null): Intent =
        Intent(context, device.activity).setAction(action ?: Intent.ACTION_MAIN).putExtra(EXTRA_JOIN, join)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    /** The notification of the running measurement. */
    const val NOTICE_ID = 1

    private const val EXTRA_JOIN = "join"

    /** What an intent asks the screen to do; once only, not again when the app is reopened from the recent ones. */
    fun wishOf(intent: Intent?): Wish? {
        if (intent == null || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
        return when (intent.action) {
            ACTION_START -> Wish(null)
            ACTION_JOIN -> intent.getStringExtra(EXTRA_JOIN)?.let { Wish(it) }
            else -> null
        }
    }

    const val ACTION_START = "io.github.jnbp.speedwave.START"
    const val ACTION_JOIN = "io.github.jnbp.speedwave.JOIN"
}
