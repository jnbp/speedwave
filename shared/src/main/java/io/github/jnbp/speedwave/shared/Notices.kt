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
import androidx.core.graphics.drawable.IconCompat
import io.github.jnbp.speedwave.core.CalmNumber
import io.github.jnbp.speedwave.core.LiveState
import io.github.jnbp.speedwave.core.Source
import io.github.jnbp.speedwave.core.SpeedFormat
import io.github.jnbp.speedwave.core.VoiceLevel
import io.github.jnbp.speedwave.core.scaleEnd
import kotlin.math.roundToInt

/** The notification of a running measurement (a Live Update where the system has them) and the question after a long stop. */
internal object Notices {
    const val LIVE_ID = Speedwave.NOTICE_ID
    private const val ASK_ID = 2
    private const val LOST_ID = 3
    private const val LIVE = "live"
    private const val ASK = "ask"

    private var calm = CalmNumber()

    fun build(context: Context, state: LiveState?): Notification {
        channels(context)
        val mirrored = state != null && state.source != Speedwave.device.source
        val settings = Store.settings.value
        val format = SpeedFormat(settings.unit)
        val phone = Speedwave.device.source == Source.Phone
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
            val speed = format.calm(state.speed, calm)
            builder.setContentTitle("$speed ${format.unit.label}")
                .setContentText(noticeLine(context.resources, state, format))
                // Only the number: there is little room in the status bar, and the dial beside it says what it is.
                .setShortCriticalText(speed)
                .setWhen(state.startMs)
                .setShowWhen(true)
                .setUsesChronometer(true)
            if (phone) {
                val top = format.value(state.max)
                val now = format.value(state.speed)
                val share = now / scaleEnd(maxOf(top, now)).coerceAtLeast(30)
                builder.setSmallIcon(IconCompat.createWithBitmap(NoticePictures.icon(share)))
                    .setLargeIcon(NoticePictures.large(context, share))
                    .setStyle(
                        NotificationCompat.ProgressStyle()
                            .addProgressSegment(NotificationCompat.ProgressStyle.Segment(100).setColor(context.getColor(android.R.color.system_accent1_600)))
                            .setProgress(if (top > 0f) (now / top * 100).roundToInt().coerceIn(0, 100) else 0)
                            .setProgressTrackerIcon(IconCompat.createWithResource(context, R.drawable.ic_wave)),
                    )
                val locked = TouchLock.locked.value
                builder.addAction(0, context.getString(if (locked) R.string.unlock else R.string.lock), action(context, ActionReceiver.LOCK))
                // Three buttons are shown at most.
                if (settings.voice != VoiceLevel.Off && !(mirrored && (settings.measureBoth || state.counting.day))) {
                    builder.addAction(0, context.getString(if (Voice.quiet.value) R.string.voice_on else R.string.voice_off), action(context, ActionReceiver.QUIET))
                }
            }
            if (mirrored) {
                builder.setSubText(context.getString(if (state.source == Source.Watch) R.string.on_watch else R.string.on_phone))
                // The other device fell silent: this does not stay for ever.
                builder.setTimeoutAfter(10 * 60_000L)
                if (settings.measureBoth || state.counting.day && phone) {
                    builder.addAction(0, context.getString(if (settings.measureBoth) R.string.measure_here_too else R.string.day_here), open(context, Speedwave.ACTION_JOIN, state.sessionId))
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
        if (fresh && state.counting.day && state.source == Source.Watch && Speedwave.device.source == Source.Phone && Recorder.hasPermission(context)) dayOnWatch(context, state)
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

    /** The watch began a whole day; the phone has the battery for it, but may only start once it is touched. */
    private fun dayOnWatch(context: Context, state: LiveState) {
        post(
            context, ASK_ID,
            NotificationCompat.Builder(context, ASK)
                .setSmallIcon(R.drawable.ic_wave)
                .setContentTitle(context.getString(R.string.day_watch_title))
                .setContentText(context.getString(R.string.day_watch_text))
                .setContentIntent(open(context, Speedwave.ACTION_JOIN, state.sessionId))
                .setAutoCancel(true)
                .build(),
        )
    }

    /** The phone measured the day and has not been heard for minutes: the watch can go on. */
    fun dayLost(context: Context, id: String) {
        channels(context)
        post(
            context, LOST_ID,
            NotificationCompat.Builder(context, ASK)
                .setSmallIcon(R.drawable.ic_wave)
                .setOnlyAlertOnce(true)
                .setContentTitle(context.getString(R.string.day_lost_title))
                .setContentText(context.getString(R.string.day_lost_text))
                .setContentIntent(open(context, Speedwave.ACTION_JOIN, id))
                .setAutoCancel(true)
                .addAction(0, context.getString(R.string.go_on), open(context, Speedwave.ACTION_JOIN, id))
                .build(),
        )
    }

    /** The end chosen for a whole day has come while still on the way. */
    fun dayOver(context: Context) {
        channels(context)
        post(
            context, ASK_ID,
            NotificationCompat.Builder(context, ASK)
                .setSmallIcon(R.drawable.ic_wave)
                .setContentTitle(context.getString(R.string.day_over_title))
                .setContentText(context.getString(R.string.day_over_text))
                .setContentIntent(open(context, null))
                .setAutoCancel(true)
                .addAction(0, context.getString(R.string.go_on), action(context, ActionReceiver.GO_ON))
                .addAction(0, context.getString(R.string.stop), action(context, ActionReceiver.STOP))
                .build(),
        )
    }

    fun stoppedByItself(context: Context, text: Int) {
        channels(context)
        post(
            context, ASK_ID,
            NotificationCompat.Builder(context, ASK)
                .setSmallIcon(R.drawable.ic_wave)
                .setContentTitle(context.getString(R.string.stopped_title))
                .setContentText(context.getString(text))
                .setContentIntent(open(context, null))
                .setAutoCancel(true)
                .build(),
        )
    }

    /** At once, after a button of the notification itself. */
    fun refresh(context: Context) {
        Recorder.shown.value?.let { post(context, LIVE_ID, build(context, it)) }
    }

    fun clearLost(context: Context) = manager(context).cancel(LOST_ID)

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
            LOCK -> {
                TouchLock.toggle()
                Notices.refresh(context)
            }
            QUIET -> {
                Voice.toggleQuiet()
                Notices.refresh(context)
            }
        }
    }

    companion object {
        const val STOP = "io.github.jnbp.speedwave.STOP"
        const val LOCK = "io.github.jnbp.speedwave.LOCK"
        const val QUIET = "io.github.jnbp.speedwave.QUIET"
        const val GO_ON = "io.github.jnbp.speedwave.GO_ON"
    }
}
