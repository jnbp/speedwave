package io.github.jnbp.speedwave.wear

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.jnbp.speedwave.shared.Speedwave
import io.github.jnbp.speedwave.shared.Store
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.ZoneId

/**
 * "Today" on tile and watch face is over at midnight: one redraw then, and only while a ride of
 * the last days is shown there. It does not wake the watch, it waits until something else does.
 */
object Midnight {
    fun plan(context: Context) {
        Speedwave.scope.launch {
            val rides = withTimeoutOrNull(10_000) { Store.history.filterNotNull().first() }
            val alarms = context.getSystemService(AlarmManager::class.java)
            val intent = PendingIntent.getBroadcast(
                context, 31, Intent(context, MidnightReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            if (Store.recent(rides) == null) {
                alarms.cancel(intent)
                return@launch
            }
            val next = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            alarms.set(AlarmManager.RTC, next + 5_000, intent)
        }
    }
}

class MidnightReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Speedwave.device.surfaces(context.applicationContext)
}
