package io.github.jnbp.speedwave.shared

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Wakes the watch when the phone that measures a whole day for it has not been heard for minutes. */
class SilenceGuard : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        intent.getStringExtra(ID)?.let(Recorder::onSilence)
    }

    companion object {
        private const val ID = "id"

        private fun pending(context: Context, id: String?): PendingIntent = PendingIntent.getBroadcast(
            context, 21, Intent(context, SilenceGuard::class.java).putExtra(ID, id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        internal fun set(context: Context, id: String, atMs: Long) {
            runCatching { context.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, pending(context, id)) }
        }

        internal fun cancel(context: Context) {
            runCatching { context.getSystemService(AlarmManager::class.java).cancel(pending(context, null)) }
        }
    }
}
