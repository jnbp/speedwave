package io.github.jnbp.speedwave.shared

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import io.github.jnbp.speedwave.core.LiveState
import io.github.jnbp.speedwave.core.SpeedFormat

/** The notification of a running measurement (a Live Update where the system has them) and the question after a long stop. */
internal object Notices {
    const val LIVE_ID = Speedwave.NOTICE_ID
    private const val ASK_ID = 2
    private const val LIVE = "live"
    private const val ASK = "ask"

    fun build(context: Context, state: LiveState?): Notification {
        channels(context)
        val mirrored = state != null && state.source != Speedwave.device.source
        val format = SpeedFormat(Store.settings.value.unit)
        val builder = NotificationCompat.Builder(context, LIVE)
            .setSmallIcon(R.drawable.ic_wave)
            .setContentIntent(open(context, null))
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setLocalOnly(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, context.getString(R.string.stop), action(context, ActionReceiver.STOP))
            .setRequestPromotedOngoing(true)
        if (state == null) {
            builder.setContentTitle(context.getString(R.string.measuring))
        } else {
            builder.setContentTitle("${format.live(state.speed)} ${format.unit.label}")
                .setContentText(context.getString(R.string.notice_line, format.fine(state.max), format.distance(state.distance)))
                .setShortCriticalText("${format.live(state.speed)} ${format.unit.label}")
                .setWhen(state.startMs)
                .setShowWhen(true)
                .setUsesChronometer(true)
            if (mirrored) {
                builder.setSubText(context.getString(if (state.source == io.github.jnbp.speedwave.core.Source.Watch) R.string.on_watch else R.string.on_phone))
                // The other device fell silent: this does not stay for ever.
                builder.setTimeoutAfter(10 * 60_000L)
                if (Store.settings.value.measureBoth) {
                    builder.addAction(0, context.getString(R.string.measure_here_too), open(context, Speedwave.ACTION_JOIN, state.sessionId))
                }
            }
        }
        Speedwave.device.decorate(context, builder, state)
        return builder.build()
    }

    fun update(context: Context, state: LiveState) = post(context, LIVE_ID, build(context, state))

    private var mirrorShownMs = 0L

    fun showMirror(context: Context, state: LiveState, fresh: Boolean) {
        val now = System.currentTimeMillis()
        if (!fresh && now - mirrorShownMs < 5_000) return
        mirrorShownMs = now
        post(context, LIVE_ID, build(context, state))
    }

    fun askStop(context: Context) {
        channels(context)
        post(
            context, ASK_ID,
            NotificationCompat.Builder(context, ASK)
                .setSmallIcon(R.drawable.ic_wave)
                .setContentTitle(context.getString(R.string.ask_title))
                .setContentText(context.getString(R.string.ask_text))
                .setContentIntent(open(context, null))
                .setAutoCancel(true)
                .addAction(0, context.getString(R.string.go_on), action(context, ActionReceiver.GO_ON))
                .addAction(0, context.getString(R.string.stop), action(context, ActionReceiver.STOP))
                .build(),
        )
    }

    /** The time chosen at the start is nearly over. */
    fun endsSoon(context: Context) {
        channels(context)
        post(
            context, ASK_ID,
            NotificationCompat.Builder(context, ASK)
                .setSmallIcon(R.drawable.ic_wave)
                .setContentTitle(context.getString(R.string.ends_title))
                .setContentText(context.getString(R.string.ends_text))
                .setContentIntent(open(context, null))
                .setAutoCancel(true)
                .addAction(0, context.getString(R.string.go_on), action(context, ActionReceiver.GO_ON))
                .addAction(0, context.getString(R.string.stop), action(context, ActionReceiver.STOP))
                .build(),
        )
    }

    fun stoppedByItself(context: Context, timeUp: Boolean) {
        channels(context)
        post(
            context, ASK_ID,
            NotificationCompat.Builder(context, ASK)
                .setSmallIcon(R.drawable.ic_wave)
                .setContentTitle(context.getString(R.string.stopped_title))
                .setContentText(context.getString(if (timeUp) R.string.time_up_text else R.string.stopped_text))
                .setContentIntent(open(context, null))
                .setAutoCancel(true)
                .build(),
        )
    }

    fun clearAsk(context: Context) = manager(context).cancel(ASK_ID)

    fun clear(context: Context) = manager(context).cancel(LIVE_ID)

    @SuppressLint("MissingPermission")
    private fun post(context: Context, id: Int, notification: Notification) {
        // Without the permission the system drops it; the measurement runs all the same.
        runCatching { manager(context).notify(id, notification) }
    }

    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)

    private fun open(context: Context, action: String?, join: String? = null): PendingIntent = PendingIntent.getActivity(
        context, action.hashCode(), Speedwave.openApp(context, action, join), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun action(context: Context, name: String): PendingIntent = PendingIntent.getBroadcast(
        context, name.hashCode(), Intent(context, ActionReceiver::class.java).setAction(name),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun channels(context: Context) {
        manager(context).createNotificationChannels(
            listOf(
                NotificationChannel(LIVE, context.getString(R.string.channel_live), NotificationManager.IMPORTANCE_DEFAULT).apply { setSound(null, null) },
                NotificationChannel(ASK, context.getString(R.string.channel_ask), NotificationManager.IMPORTANCE_HIGH),
            ),
        )
    }
}

class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            STOP -> {
                Notices.clearAsk(context)
                Recorder.stop()
                Notices.clear(context)
            }
            GO_ON -> Recorder.goOn()
        }
    }

    companion object {
        const val STOP = "io.github.jnbp.speedwave.STOP"
        const val GO_ON = "io.github.jnbp.speedwave.GO_ON"
    }
}
