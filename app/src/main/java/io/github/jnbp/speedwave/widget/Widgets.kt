package io.github.jnbp.speedwave.widget

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.os.PowerManager
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionSendBroadcast
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import io.github.jnbp.speedwave.R
import io.github.jnbp.speedwave.core.LiveState
import io.github.jnbp.speedwave.core.SpeedFormat
import io.github.jnbp.speedwave.shared.ActionReceiver
import io.github.jnbp.speedwave.shared.QuickActivity
import io.github.jnbp.speedwave.shared.Recorder
import io.github.jnbp.speedwave.shared.Speedwave
import io.github.jnbp.speedwave.shared.Store
import io.github.jnbp.speedwave.shared.quickStartText
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import io.github.jnbp.speedwave.shared.R as S

/** Redraws widgets and the quick settings tile; nothing runs on a schedule. */
object Surfaces {
    private var following: Job? = null

    fun refresh(context: Context) {
        Speedwave.scope.launch {
            StartWidget().updateAll(context)
            LastWidget().updateAll(context)
        }
        runCatching { TileService.requestListeningState(context, ComponentName(context, QuickTile::class.java)) }
        follow(context)
    }

    /** While a measurement runs the widget shows its speed, as long as someone can see the screen. */
    @Synchronized
    private fun follow(context: Context) {
        if (following?.isActive == true) return
        following = Speedwave.scope.launch {
            val power = context.getSystemService(PowerManager::class.java)
            delay(STEP_MS)
            while (Recorder.shown.value != null) {
                if (power.isInteractive) StartWidget().updateAll(context)
                delay(STEP_MS)
            }
            StartWidget().updateAll(context)
        }
    }

    private const val STEP_MS = 2_000L
}

class StartWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(SMALL, LARGE))

    override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent {
        val live by Recorder.shown.collectAsState()
        val settings by Store.settings.collectAsState()
        GlanceTheme { StartContent(live, SpeedFormat(settings.unit), settings.quickMinutes) }
    }
}

private val SMALL = DpSize(110.dp, 48.dp)
private val LARGE = DpSize(180.dp, 110.dp)

@Composable
private fun StartContent(live: LiveState?, format: SpeedFormat, minutes: Int) {
    val context = LocalContext.current
    val startText = quickStartText(context.resources, minutes)
    val large = LocalSize.current.height >= LARGE.height
    val back = if (live != null) GlanceTheme.colors.primary else GlanceTheme.colors.tertiaryContainer
    val ink = if (live != null) GlanceTheme.colors.onPrimary else GlanceTheme.colors.onTertiaryContainer
    val open = if (live != null) actionStartActivity(Speedwave.openApp(context)) else actionStartActivity(Intent(context, QuickActivity::class.java))
    val box = GlanceModifier.fillMaxSize().cornerRadius(28.dp).background(back).clickable(open)
    when {
        live == null -> Row(box.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
            Image(ImageProvider(S.drawable.ic_wave), null, GlanceModifier.width(26.dp).height(26.dp), colorFilter = ColorFilter.tint(ink))
            Spacer(GlanceModifier.width(10.dp))
            Text(startText, style = TextStyle(color = ink, fontSize = if (startText.length > 8) (if (large) 22.sp else 17.sp) else if (large) 30.sp else 22.sp, fontWeight = FontWeight.Bold), maxLines = 1)
        }
        large -> Column(box.padding(16.dp)) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Text(format.live(live.speed), style = TextStyle(color = ink, fontSize = 48.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                Text(" " + format.unit.label, GlanceModifier.padding(bottom = 8.dp), style = TextStyle(color = ink, fontSize = 15.sp), maxLines = 1)
            }
            Spacer(GlanceModifier.defaultWeight())
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(GlanceModifier.defaultWeight()) {
                    Text("${context.getString(S.string.max_short)} ${format.fine(live.max)}", style = TextStyle(color = ink, fontSize = 16.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                    Text(format.distance(live.distance), style = TextStyle(color = ink, fontSize = 14.sp), maxLines = 1)
                }
                StopButton()
            }
        }
        else -> Row(box.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(format.live(live.speed), GlanceModifier.defaultWeight(), style = TextStyle(color = ink, fontSize = 28.sp, fontWeight = FontWeight.Bold), maxLines = 1)
            StopButton()
        }
    }
}

@Composable
private fun StopButton() {
    val context = LocalContext.current
    Box(
        GlanceModifier.background(GlanceTheme.colors.tertiaryContainer).cornerRadius(20.dp).padding(horizontal = 14.dp, vertical = 8.dp)
            .clickable(actionSendBroadcast(Intent(context, ActionReceiver::class.java).setAction(ActionReceiver.STOP))),
    ) { Text(context.getString(S.string.stop), style = TextStyle(color = GlanceTheme.colors.onTertiaryContainer, fontSize = 16.sp, fontWeight = FontWeight.Bold), maxLines = 1) }
}

class StartWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StartWidget()
}

class LastWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent {
        val history by Store.history.collectAsState()
        val settings by Store.settings.collectAsState()
        val format = SpeedFormat(settings.unit)
        val last = history?.firstOrNull()
        GlanceTheme {
            Box(
                GlanceModifier.fillMaxSize().cornerRadius(28.dp).background(GlanceTheme.colors.widgetBackground)
                    .clickable(actionStartActivity(Speedwave.openApp(LocalContext.current))),
                contentAlignment = Alignment.BottomStart,
            ) {
                if (last != null && last.shape.size > 1) {
                    val picture = hill(last.shape)
                    Image(
                        ImageProvider(picture), null, GlanceModifier.fillMaxWidth().fillMaxHeight(), contentScale = ContentScale.FillBounds,
                        colorFilter = ColorFilter.tint(GlanceTheme.colors.primaryContainer),
                    )
                }
                Column(GlanceModifier.fillMaxSize().padding(18.dp)) {
                    if (last == null) {
                        Text(LocalContext.current.getString(R.string.history_empty), style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 16.sp))
                    } else {
                        Text(LocalContext.current.getString(R.string.widget_last), style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp), maxLines = 1)
                        Text(
                            "${format.fine(last.max)} ${format.unit.label}",
                            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 34.sp, fontWeight = FontWeight.Bold), maxLines = 1,
                        )
                        Spacer(GlanceModifier.defaultWeight())
                        Text(
                            "${format.distance(last.distance)}, ${LocalContext.current.getString(S.string.average_moving)} ${format.fine(last.averageMoving)}",
                            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 15.sp), maxLines = 1,
                        )
                    }
                }
            }
        }
    }

    private fun hill(shape: List<Float>): Bitmap {
        val width = 480
        val height = 220
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val top = shape.max().coerceAtLeast(0.1f)
        val path = Path().apply {
            moveTo(0f, height.toFloat())
            shape.forEachIndexed { i, speed -> lineTo(width * i / (shape.size - 1f), height - height * 0.72f * speed / top) }
            lineTo(width.toFloat(), height.toFloat())
            close()
        }
        Canvas(bitmap).drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = androidx.compose.ui.graphics.Color.White.toArgb() })
        return bitmap
    }
}

class LastWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = LastWidget()
}

/** Quick settings: starts and stops at once, the app stays closed. */
class QuickTile : TileService() {
    override fun onStartListening() {
        val running = Recorder.shown.value != null
        qsTile?.apply {
            state = if (running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            subtitle = getString(if (running) S.string.stop else S.string.start)
            updateTile()
        }
    }

    override fun onClick() {
        if (Recorder.shown.value != null) {
            Recorder.stop()
            onStartListening()
            return
        }
        val intent = Intent(this, QuickActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 7, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
            startActivityAndCollapse(intent)
        }
    }
}
