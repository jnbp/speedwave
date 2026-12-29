package io.github.jnbp.speedwave.wear

import android.app.Application
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import io.github.jnbp.speedwave.core.LiveState
import io.github.jnbp.speedwave.core.Source
import io.github.jnbp.speedwave.core.SpeedFormat
import io.github.jnbp.speedwave.shared.Device
import io.github.jnbp.speedwave.shared.Recorder
import io.github.jnbp.speedwave.shared.Speedwave
import io.github.jnbp.speedwave.shared.Store
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import io.github.jnbp.speedwave.shared.R as S

class SpeedwaveApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Speedwave.init(this, Device(Source.Watch, MainActivity::class.java, decorate = ::onWatchFace, surfaces = ::refresh))
        Midnight.plan(this)
    }

    private fun refresh(context: Context) {
        runCatching { TileService.getUpdater(context).requestUpdate(SpeedTile::class.java) }
        ask(context, MaxComplication::class.java)
        ask(context, SpeedComplication::class.java)
        follow(context)
        Midnight.plan(context)
    }

    private fun ask(context: Context, source: Class<*>) =
        runCatching { ComplicationDataSourceUpdateRequester.create(context, ComponentName(context, source)).requestUpdateAll() }

    private var following: Job? = null

    /** While measuring and the display is on, the speed on the watch face follows. */
    @Synchronized
    private fun follow(context: Context) {
        if (following?.isActive == true) return
        following = Speedwave.scope.launch {
            val power = context.getSystemService(PowerManager::class.java)
            var round = 0
            delay(3_000)
            while (Recorder.shown.value != null) {
                if (power.isInteractive) {
                    ask(context, SpeedComplication::class.java)
                    if (++round % 3 == 0) runCatching { TileService.getUpdater(context).requestUpdate(SpeedTile::class.java) }
                }
                delay(3_000)
            }
            ask(context, SpeedComplication::class.java)
        }
    }

    /** The small icon on the watch face that leads back, with the time running and the maximum. */
    private fun onWatchFace(context: Context, builder: NotificationCompat.Builder, state: LiveState?) {
        val open = PendingIntent.getActivity(context, 11, Speedwave.openApp(context), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val since = SystemClock.elapsedRealtime() - (state?.elapsedMs(System.currentTimeMillis()) ?: 0L)
        val status = Status.Builder().addPart("time", Status.StopwatchPart(since))
        if (state != null && state.max > 0f) {
            val format = SpeedFormat(Store.settings.value.unit)
            status.addPart("max", Status.TextPart("${context.getString(S.string.max_short)} ${format.fine(state.max)}")).addTemplate("#max#  #time#")
        } else status.addTemplate("#time#")
        OngoingActivity.Builder(context, Speedwave.NOTICE_ID, builder)
            .setStaticIcon(S.drawable.ic_wave)
            .setTouchIntent(open)
            .setStatus(status.build())
            .build()
            .apply(context)
    }
}
